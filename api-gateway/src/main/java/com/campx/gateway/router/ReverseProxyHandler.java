package com.campx.gateway.router;

import com.campx.gateway.config.GatewayConfig;
import com.campx.gateway.filter.CorrelationFilter;
import com.campx.gateway.model.ErrorResponse;
import com.campx.gateway.security.GatewayRateLimiter;
import com.campx.gateway.security.SupabaseJwtValidator;
import com.campx.gateway.security.JwtValidationException;
import com.campx.gateway.identity.IdentityResolutionResult;
import com.campx.gateway.identity.ResolvedIdentity;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.api.FlowTracker;
import com.campx.logger.context.LogContext;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reverse proxy handler that dynamically dispatches client requests to the
 * appropriate downstream microservice (Institute Admin, College Admin, or
 * Course
 * Management) while injecting correlation tokens and recording execution flow
 * metrics.
 * <p>
 * Key capabilities:
 * <ul>
 * <li><b>Context Extraction</b>: Populates {@link LogContext} from
 * {@code X-Trace-Id},
 * {@code X-Tenant-Id}, and security role headers.</li>
 * <li><b>Dynamic Prefix Routing</b>: Resolves destination URLs using longest
 * matching
 * registered route prefix.</li>
 * <li><b>Direct Endpoints</b>: Intercepts {@code /actuator/health} and
 * {@code /api/v1/auth/me} directly at the edge.</li>
 * <li><b>Authoritative Identity Resolution</b>: Resolves business roles, tenant
 * membership,
 * and account status from trusted database persistence records.</li>
 * <li><b>Header & Stream Propagation</b>: Copies HTTP headers and request
 * bodies,
 * handles HTTP keep-alive, and returns downstream headers and payloads.</li>
 * <li><b>Error Normalization</b>: Converts upstream timeouts, network partition
 * errors,
 * and unmapped routes into RFC 7807 {@link ErrorResponse} JSON payloads.</li>
 * </ul>
 * </p>
 *
 * @author CampX Platform Engineering Team
 * @version 2.0.0
 * @since 2.0.0
 */
public class ReverseProxyHandler implements HttpHandler {

    /**
     * Logger instance for the reverse proxy routing lifecycle.
     */
    private static final CampXLogger logger = CampXLoggerFactory.getLogger(ReverseProxyHandler.class);

    /**
     * Circuit breaker state tracking: target host:port -> open-until epoch millis
     * (REC-01).
     */
    private static final ConcurrentHashMap<String, Long> CIRCUIT_BREAKER = new ConcurrentHashMap<>();

    /**
     * Cooldown period for tripped circuit breaker (10 seconds).
     */
    private static final long CIRCUIT_BREAKER_COOLDOWN_MS = 10000L;

    public static final String PROP_CONNECT_TIMEOUT_LOCAL_MS = "campx.gateway.connect.timeout.local.ms";
    public static final String ENV_CONNECT_TIMEOUT_LOCAL_MS = "CAMPX_GATEWAY_CONNECT_TIMEOUT_LOCAL_MS";
    public static final int DEFAULT_CONNECT_TIMEOUT_LOCAL_MS = 2000;

    public static final String PROP_CONNECT_TIMEOUT_REMOTE_MS = "campx.gateway.connect.timeout.remote.ms";
    public static final String ENV_CONNECT_TIMEOUT_REMOTE_MS = "CAMPX_GATEWAY_CONNECT_TIMEOUT_REMOTE_MS";
    public static final int DEFAULT_CONNECT_TIMEOUT_REMOTE_MS = 3000;

    public static final String PROP_READ_TIMEOUT_LOCAL_MS = "campx.gateway.read.timeout.local.ms";
    public static final String ENV_READ_TIMEOUT_LOCAL_MS = "CAMPX_GATEWAY_READ_TIMEOUT_LOCAL_MS";
    public static final int DEFAULT_READ_TIMEOUT_LOCAL_MS = 30000;

    public static final String PROP_READ_TIMEOUT_REMOTE_MS = "campx.gateway.read.timeout.remote.ms";
    public static final String ENV_READ_TIMEOUT_REMOTE_MS = "CAMPX_GATEWAY_READ_TIMEOUT_REMOTE_MS";
    public static final int DEFAULT_READ_TIMEOUT_REMOTE_MS = 15000;

    public static int getLocalConnectTimeoutMs() {
        String prop = System.getProperty(PROP_CONNECT_TIMEOUT_LOCAL_MS);
        if (prop != null && !prop.trim().isEmpty()) {
            try { return Integer.parseInt(prop.trim()); } catch (NumberFormatException ignored) {}
        }
        String env = System.getenv(ENV_CONNECT_TIMEOUT_LOCAL_MS);
        if (env != null && !env.trim().isEmpty()) {
            try { return Integer.parseInt(env.trim()); } catch (NumberFormatException ignored) {}
        }
        return DEFAULT_CONNECT_TIMEOUT_LOCAL_MS;
    }

    public static int getRemoteConnectTimeoutMs() {
        String prop = System.getProperty(PROP_CONNECT_TIMEOUT_REMOTE_MS);
        if (prop != null && !prop.trim().isEmpty()) {
            try { return Integer.parseInt(prop.trim()); } catch (NumberFormatException ignored) {}
        }
        String env = System.getenv(ENV_CONNECT_TIMEOUT_REMOTE_MS);
        if (env != null && !env.trim().isEmpty()) {
            try { return Integer.parseInt(env.trim()); } catch (NumberFormatException ignored) {}
        }
        return DEFAULT_CONNECT_TIMEOUT_REMOTE_MS;
    }

    public static int getLocalReadTimeoutMs() {
        String prop = System.getProperty(PROP_READ_TIMEOUT_LOCAL_MS);
        if (prop != null && !prop.trim().isEmpty()) {
            try { return Integer.parseInt(prop.trim()); } catch (NumberFormatException ignored) {}
        }
        String env = System.getenv(ENV_READ_TIMEOUT_LOCAL_MS);
        if (env != null && !env.trim().isEmpty()) {
            try { return Integer.parseInt(env.trim()); } catch (NumberFormatException ignored) {}
        }
        return DEFAULT_READ_TIMEOUT_LOCAL_MS;
    }

    public static int getRemoteReadTimeoutMs() {
        String prop = System.getProperty(PROP_READ_TIMEOUT_REMOTE_MS);
        if (prop != null && !prop.trim().isEmpty()) {
            try { return Integer.parseInt(prop.trim()); } catch (NumberFormatException ignored) {}
        }
        String env = System.getenv(ENV_READ_TIMEOUT_REMOTE_MS);
        if (env != null && !env.trim().isEmpty()) {
            try { return Integer.parseInt(env.trim()); } catch (NumberFormatException ignored) {}
        }
        return DEFAULT_READ_TIMEOUT_REMOTE_MS;
    }

    /**
     * Active gateway configuration holding route table definitions.
     */
    private final GatewayConfig config;

    /**
     * Correlation filter for extracting and propagating tracing headers.
     */
    private final CorrelationFilter correlationFilter = new CorrelationFilter();

    /**
     * Constructs a ReverseProxyHandler instance with the specified gateway
     * configuration.
     *
     * @param config The active {@link GatewayConfig} providing the route mappings.
     */
    public ReverseProxyHandler(GatewayConfig config) {
        this.config = config;
    }

    /**
     * Dispatches an incoming HTTP client exchange to the matching downstream
     * service.
     *
     * @param exchange The {@link HttpExchange} containing client request and
     *                 response channels.
     * @throws IOException If an I/O error occurs during proxying.
     */
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        // 1. Initialize correlation & LogContext
        String traceId = correlationFilter.apply(exchange);

        try (FlowTracker flow = logger.flow("GatewayRouteDispatch", "GW-" + traceId)) {
            logger.info("Incoming Gateway request: [{}] {} from {}", method, path, exchange.getRemoteAddress());

            // 2. Handle CORS preflight and origin verification
            String origin = exchange.getRequestHeaders().getFirst("Origin");
            if ("OPTIONS".equalsIgnoreCase(method)) {
                if (origin != null && !origin.trim().isEmpty()) {
                    origin = origin.trim();
                    java.util.List<String> allowed = config.getAllowedOrigins();
                    if (allowed.contains(origin) || allowed.contains("*")) {
                        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", origin);
                        exchange.getResponseHeaders().set("Access-Control-Allow-Credentials", "true");
                        exchange.getResponseHeaders().set("Access-Control-Allow-Methods",
                                "GET, POST, PUT, DELETE, OPTIONS, PATCH");
                        exchange.getResponseHeaders().set("Access-Control-Allow-Headers",
                                "Authorization, Content-Type, X-Trace-Id, X-Tenant-Id, X-User-Id, X-User-Role, X-Correlation-Id");
                        exchange.getResponseHeaders().set("Access-Control-Max-Age", "86400");
                        exchange.getResponseHeaders().add("Vary", "Origin");
                        exchange.sendResponseHeaders(204, -1);
                        return;
                    } else {
                        logger.warn("Gateway rejected preflight CORS from unauthorized origin: {}", origin);
                        sendError(exchange, 403, "Forbidden", "GATEWAY_CORS_ORIGIN_DENIED",
                                "Origin not permitted: " + origin, path);
                        return;
                    }
                } else {
                    // Standard OPTIONS request without Origin header
                    exchange.getResponseHeaders().set("Allow", "GET, POST, PUT, DELETE, OPTIONS, PATCH");
                    exchange.sendResponseHeaders(204, -1);
                    return;
                }
            }

            // 3. Health check endpoint handled directly
            if ("/actuator/health".equals(path)) {
                sendJson(exchange, 200, "{\"status\":\"UP\",\"gateway\":\"CampXSync-API-Gateway\"}");
                return;
            }

            // 4. Authenticated current identity endpoint handled directly at Gateway edge
            if ("/api/v1/auth/me".equals(path)) {
                handleAuthMe(exchange, method, path);
                return;
            }

            // 5. Resolve target downstream destination URL
            String query = exchange.getRequestURI().getQuery();
            String destinationUrlStr = resolveDestinationUrl(path, query);
            if (destinationUrlStr == null) {
                logger.warn("No route registered for request path: {}", path);
                sendError(exchange, 404, "Not Found", "GATEWAY_ROUTE_NOT_FOUND",
                        "No route registered for request path: " + path, path);
                return;
            }
            // Cutover: retired monolith routes return HTTP 410 Gone (IADM-02 / IADM-04).
            if (destinationUrlStr.startsWith("gone:")) {
                // destination looks like gone://iadm04-cutover-billing or gone://iadm02-cutover-policies
                boolean iadm04 = destinationUrlStr.contains("iadm04-cutover");
                if (iadm04) {
                    sendError(exchange, 410, "Gone", "IADM04_CUTOVER_GONE",
                            "This monolith billing route has been retired. Use /api/v1/iadm/04 "
                                    + "(Next.js BFF /api/platform/billing* or /api/institution/billing*).",
                            path);
                } else {
                    sendError(exchange, 410, "Gone", "IADM02_CUTOVER_GONE",
                            "This platform configuration route has been retired. Use /api/v1/iadm/02 "
                                    + "(Next.js BFF /api/platform/configuration*).",
                            path);
                }
                return;
            }

            // 6. Validate incoming Supabase JWT at Gateway boundary when security is enabled.
            // Exception (HRM06-OD-08 / G1-4): Unauthenticated GET /api/v1/hrm/06/public/postings
            // resolves tenantSlug -> core.tenants(id) and synthesizes gateway-signed PUBLIC_CAREERS claim.
            SupabaseJwtValidator.VerifiedClaims verifiedClaims = null;
            boolean isPublicCareersRequest = false;
            boolean isPublicVerifyLetterRequest = false;
            String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
            boolean hasBearer = authHeader != null && authHeader.trim().regionMatches(true, 0, "Bearer ", 0, 7);
            if ("GET".equalsIgnoreCase(method) && "/api/v1/hrm/06/public/postings".equals(path) && !hasBearer) {
                String slug = extractTenantSlug(query, exchange.getRequestHeaders());
                if (slug == null || slug.isEmpty()) {
                    sendError(exchange, 400, "Bad Request", "HRM06_TENANT_SLUG_REQUIRED",
                            "tenantSlug query parameter or X-Tenant-Slug header is required for public careers board.", path);
                    return;
                }
                UUID resolvedTenantId = config.getIdentityResolver() != null
                        ? config.getIdentityResolver().resolveTenantIdBySlug(slug) : null;
                if (resolvedTenantId == null) {
                    sendError(exchange, 404, "Not Found", "HRM06_TENANT_NOT_FOUND",
                            "Unknown or inactive careers portal tenant slug.", path);
                    return;
                }
                verifiedClaims = new SupabaseJwtValidator.VerifiedClaims(
                        "00000000-0000-0000-0000-000000000000",
                        resolvedTenantId.toString(),
                        "PUBLIC_CAREERS",
                        null);
                isPublicCareersRequest = true;
            } else if ("GET".equalsIgnoreCase(method)
                    && ("/api/v1/hrm/07/public/verify-letter".equals(path) || "/api/v1/hrm/07/public/verify-letter/".equals(path))
                    && !hasBearer) {
                // Explicit single-route unauthenticated exception for HRM-07 public verify-letter (US-005, US-029)
                verifiedClaims = new SupabaseJwtValidator.VerifiedClaims(
                        "00000000-0000-0000-0000-000000000000",
                        "00000000-0000-0000-0000-000000000000",
                        "PUBLIC_VERIFY_LETTER",
                        null);
                isPublicVerifyLetterRequest = true;
            } else if (config.isInternalAuthEnabled()) {
                try {
                    verifiedClaims = SupabaseJwtValidator.validate(
                            authHeader, config.getJwksClient(), config.getSupabaseJwtIssuer());
                } catch (JwtValidationException e) {
                    logger.warn("Gateway rejected unauthenticated request to [{} {}]: {}", method, path,
                            e.getMessage());
                    sendError(exchange, e.getStatusCode(), e.getError(), e.getErrorCode(), e.getMessage(), path);
                    return;
                }
            } else if (hasBearer) {
                try {
                    if (config.getSupabaseJwtIssuer() != null && !config.getSupabaseJwtIssuer().trim().isEmpty()) {
                        verifiedClaims = SupabaseJwtValidator.validate(
                                authHeader, config.getJwksClient(), config.getSupabaseJwtIssuer());
                    }
                } catch (Exception e) {
                    logger.debug("Non-enforcing mode: provided Bearer token was not verified as Supabase JWT: {}",
                            e.getMessage());
                }
            }

            // 7. Authoritative Identity Resolution from trusted database records
            if (!isPublicCareersRequest && !isPublicVerifyLetterRequest && verifiedClaims != null && config.isIdentityResolutionEnabled()) {
                UUID userUuid;
                try {
                    userUuid = UUID.fromString(verifiedClaims.getUserId());
                } catch (IllegalArgumentException e) {
                    sendError(exchange, 401, "Unauthorized", "GATEWAY_MALFORMED_JWT",
                            "Invalid UUID format in sub claim", path);
                    return;
                }

                IdentityResolutionResult resolution = config.getIdentityResolver().resolveIdentity(userUuid);
                if (!resolution.isSuccess()) {
                    logger.warn("Gateway rejected request to [{} {}]: identity resolution failed for {}: {}",
                            method, path, verifiedClaims.getUserId(), resolution.getMessage());
                    String failureReason = resolution.getFailureReason();
                    String errorCode = "GATEWAY_" + failureReason.toUpperCase(Locale.ROOT);
                    int statusCode = "database_error".equalsIgnoreCase(failureReason) ? 500 : 403;
                    String errorTitle = "database_error".equalsIgnoreCase(failureReason) ? "Internal Server Error"
                            : "Forbidden";
                    sendError(exchange, statusCode, errorTitle, errorCode, resolution.getMessage(), path);
                    return;
                }

                ResolvedIdentity identity = resolution.getIdentity();
                verifiedClaims = new SupabaseJwtValidator.VerifiedClaims(
                        identity.getUserId(),
                        identity.getTenantId() != null ? identity.getTenantId() : "",
                        identity.getBusinessRole(),
                        identity.getCollegeId());
            }

            // 7b. In-memory rate limit after authentication, before the downstream call.
            // Counters are per Gateway instance only — not shared across JVMs.
            // Keys use Gateway-verified tenant + user only; client identity headers are ignored.
            String rateGroup = GatewayRateLimiter.resolveRouteGroup(path);
            if (rateGroup != null) {
                GatewayRateLimiter limiter = config.getRateLimiter();
                String rateUser = resolveRateLimitUserId(verifiedClaims, exchange);
                String rateTenant = resolveRateLimitTenantId(verifiedClaims);
                if (GatewayRateLimiter.GROUP_HRM07_VERIFY.equals(rateGroup)) {
                    // Owner Step 0 Decision #3: key hrm07-verify strictly by peer socket IP (never trust spoofed X-Forwarded-For)
                    String peerIp = (exchange.getRemoteAddress() != null && exchange.getRemoteAddress().getAddress() != null)
                            ? exchange.getRemoteAddress().getAddress().getHostAddress()
                            : "unknown";
                    rateTenant = "public-verify";
                    rateUser = "ip:" + peerIp;
                }
                String collegeRef = resolveRateLimitCollegeRef(verifiedClaims);
                String correlation = LogContext.getTraceId();
                if (correlation == null || correlation.isEmpty()) {
                    correlation = exchange.getResponseHeaders().getFirst("X-Trace-Id");
                }
                if (correlation == null || correlation.isEmpty()) {
                    correlation = java.util.UUID.randomUUID().toString();
                }
                GatewayRateLimiter.AcquireResult acquired =
                        limiter.tryAcquire(rateTenant, rateUser, rateGroup);
                if (!acquired.allowed) {
                    // Observability: group + college reference + correlation only (no payloads/tokens).
                    logger.warn("Gateway rate limit exceeded group={} collegeRef={} correlation={}",
                            rateGroup, collegeRef, correlation);
                    sendRateLimited(exchange, correlation, acquired.retryAfterSeconds);
                    return;
                }
            }

            logger.debug("Proxying [{}] {} -> {}", method, path, destinationUrlStr);
            proxyRequest(exchange, destinationUrlStr, method, verifiedClaims);
        } catch (ConnectException e) {
            logger.error("Downstream service unreachable for path [{}]: {}", path, e.getMessage());
            sendError(exchange, 503, "Service Unavailable", "GATEWAY_SERVICE_UNAVAILABLE",
                    "Downstream microservice unreachable: " + e.getMessage(), path);
        } catch (SocketTimeoutException e) {
            String msg = e.getMessage();
            boolean isConnectTimeout = msg != null && msg.toLowerCase(Locale.ROOT).contains("connect");
            if (isConnectTimeout) {
                logger.warn("Downstream service connect timeout for path [{}]: {}", path, e.getMessage());
                sendError(exchange, 503, "Service Unavailable", "GATEWAY_SERVICE_UNAVAILABLE",
                        "Downstream microservice unreachable: " + e.getMessage(), path);
            } else {
                logger.error("Downstream service timeout for path [{}]: {}", path, e.getMessage());
                sendError(exchange, 504, "Gateway Timeout", "GATEWAY_DOWNSTREAM_TIMEOUT",
                        "Downstream microservice timed out: " + e.getMessage(), path);
            }
        } catch (MalformedURLException e) {
            logger.error("Malformed downstream URL for path [{}]: {}", path, e.getMessage());
            sendError(exchange, 500, "Internal Server Error", "GATEWAY_CONFIG_ERROR",
                    "Malformed downstream routing URL: " + e.getMessage(), path);
        } catch (Exception e) {
            logger.error("Gateway proxy error for [{}]: {}", path, e.getMessage(), e);
            sendError(exchange, 502, "Bad Gateway", "GATEWAY_PROXY_ERROR",
                    "Gateway proxy failure: " + e.getMessage(), path);
        } finally {
            LogContext.clear();
        }
    }

    private static String extractTenantSlug(String query, Headers headers) {
        if (query != null && !query.isEmpty()) {
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && "tenantSlug".equals(pair.substring(0, eq))) {
                    String val = pair.substring(eq + 1).trim();
                    if (!val.isEmpty()) return val;
                }
            }
        }
        String hdr = headers != null ? headers.getFirst("X-Tenant-Slug") : null;
        return hdr != null && !hdr.trim().isEmpty() ? hdr.trim() : null;
    }

    /**
     * Resolves the matching downstream target URL from the route table.
     * <p>
     * Performs prefix matching and determines whether to preserve the full path
     * or concatenate the subpath suffix based on the target URL specification.
     * </p>
     *
     * @param path  The incoming request URI path (e.g. "/api/v1/admin/institutes").
     * @param query The optional query string, or {@code null}.
     * @return The complete downstream URL string, or {@code null} if no prefix
     *         matched.
     */
    private String resolveDestinationUrl(String path, String query) {
        Map.Entry<String, String> bestMatch = null;
        for (Map.Entry<String, String> entry : config.getRouteTable().entrySet()) {
            String prefix = entry.getKey();
            if (path.startsWith(prefix)) {
                if (bestMatch == null || prefix.length() > bestMatch.getKey().length()) {
                    bestMatch = entry;
                }
            }
        }
        if (bestMatch == null) {
            return null;
        }

        String prefix = bestMatch.getKey();
        String target = bestMatch.getValue();
        if (target != null && target.startsWith("gone:")) {
            return target;
        }
        String destination;
        try {
            URL targetUrl = new URL(target);
            String targetPath = targetUrl.getPath();
            if (targetPath == null || targetPath.isEmpty() || "/".equals(targetPath)) {
                // Target is base host (e.g., http://localhost:8081) - preserve full request
                // path
                String cleanTarget = target.replaceAll("/+$", "");
                destination = cleanTarget + (path.startsWith("/") ? path : "/" + path);
            } else {
                // Target has explicit destination path - append remaining relative path
                String remaining = path.substring(prefix.length());
                String cleanTarget = target.replaceAll("/+$", "");
                destination = cleanTarget
                        + (remaining.startsWith("/") ? remaining : (remaining.isEmpty() ? "" : "/" + remaining));
            }
        } catch (Exception e) {
            String remaining = path.substring(prefix.length());
            destination = target + remaining;
        }
        return destination + (query != null ? "?" + query : "");
    }

    /**
     * Proxies the client HTTP request to the designated downstream microservice
     * destination.
     *
     * @param clientExchange    The client's HTTP exchange.
     * @param destinationUrlStr The target downstream service URL.
     * @param method            The HTTP method (e.g. GET, POST, PUT, DELETE).
     * @throws IOException If a communication or stream transfer error occurs.
     */
    private void proxyRequest(HttpExchange clientExchange, String destinationUrlStr, String method,
            SupabaseJwtValidator.VerifiedClaims verifiedClaims) throws IOException {
        URL targetUrl = new URL(destinationUrlStr);
        String hostPortKey = targetUrl.getHost() + ":"
                + (targetUrl.getPort() != -1 ? targetUrl.getPort() : targetUrl.getDefaultPort());

        // Fast circuit breaker check (REC-01)
        Long openUntil = CIRCUIT_BREAKER.get(hostPortKey);
        if (openUntil != null) {
            if (System.currentTimeMillis() < openUntil) {
                logger.warn("Circuit breaker OPEN for target [{}], rejecting immediately (<1ms)", hostPortKey);
                throw new ConnectException(
                        "Circuit breaker OPEN for " + hostPortKey + " (tripped due to recent connection failure)");
            } else {
                CIRCUIT_BREAKER.remove(hostPortKey); // cooldown elapsed, attempt probe
            }
        }

        HttpURLConnection conn = (HttpURLConnection) targetUrl.openConnection();
        setHttpMethod(conn, method);

        // REC-01: Configurable connect timeout (default 150ms for local targets, 3000ms for remote)
        boolean isLocalTarget = "localhost".equalsIgnoreCase(targetUrl.getHost())
                || "127.0.0.1".equals(targetUrl.getHost());
        int connectTimeout = isLocalTarget ? getLocalConnectTimeoutMs() : getRemoteConnectTimeoutMs();
        int readTimeout = isLocalTarget ? getLocalReadTimeoutMs() : getRemoteReadTimeoutMs();
        conn.setConnectTimeout(connectTimeout);
        // Under constrained local RAM, ACD PG-backed desks can exceed the old 10s hard cap and
        // surface as gateway/BFF 502/504. Keep configurable; never fabricate success.
        conn.setReadTimeout(readTimeout);
        conn.setInstanceFollowRedirects(false);

        // Read request body bytes up-front to calculate body SHA-256 for canonical HMAC
        byte[] body = readAllBytes(clientExchange.getRequestBody());

        // 1. Copy incoming headers to target connection EXCEPT Host, Content-Length,
        // and untrusted client identity/gateway headers which MUST be stripped
        Headers incomingHeaders = clientExchange.getRequestHeaders();
        for (Map.Entry<String, List<String>> header : incomingHeaders.entrySet()) {
            String name = header.getKey();
            if (name == null)
                continue;
            String lowerName = name.trim().toLowerCase(java.util.Locale.ROOT);
            boolean isStripped = (config.isInternalAuthEnabled() || verifiedClaims != null)
                    && com.campx.logger.security.GatewayHmacProtocol.STRIPPED_INBOUND_HEADERS.contains(lowerName);
            if (!"host".equals(lowerName) && !"content-length".equals(lowerName) && !isStripped) {
                for (String val : header.getValue()) {
                    conn.addRequestProperty(name, val);
                }
            }
        }

        // 2. Gateway HMAC Signing & Verified Identity Injection
        if (verifiedClaims != null) {
            String timestamp = String.valueOf(System.currentTimeMillis());
            String path = targetUrl.getPath();
            String bodySha256 = com.campx.logger.security.GatewayHmacProtocol.sha256Hex(body);
            String internalSecret = config.getInternalSecret();

            conn.setRequestProperty(com.campx.logger.security.GatewayHmacProtocol.HEADER_USER_ID,
                    verifiedClaims.getUserId());
            conn.setRequestProperty(com.campx.logger.security.GatewayHmacProtocol.HEADER_TENANT_ID,
                    verifiedClaims.getTenantId());
            conn.setRequestProperty(com.campx.logger.security.GatewayHmacProtocol.HEADER_USER_ROLE,
                    verifiedClaims.getRole());
            if (verifiedClaims.getCollegeId() != null && !verifiedClaims.getCollegeId().trim().isEmpty()) {
                conn.setRequestProperty(com.campx.logger.security.GatewayHmacProtocol.HEADER_COLLEGE_ID,
                        verifiedClaims.getCollegeId().trim());
            }

            if (internalSecret != null && !internalSecret.trim().isEmpty()) {
                String canonicalPayload = com.campx.logger.security.GatewayHmacProtocol.buildCanonicalPayload(
                        timestamp, method, path, verifiedClaims.getUserId(), verifiedClaims.getTenantId(), bodySha256);
                String signature = com.campx.logger.security.GatewayHmacProtocol.calculateHmac(
                        canonicalPayload, internalSecret);
                conn.setRequestProperty(com.campx.logger.security.GatewayHmacProtocol.HEADER_TIMESTAMP, timestamp);
                conn.setRequestProperty(com.campx.logger.security.GatewayHmacProtocol.HEADER_SIGNATURE, signature);
            }
        }

        // Propagate trace identifier if not already explicitly present in incoming
        // headers
        String traceId = LogContext.getTraceId();
        if (traceId != null && !traceId.isEmpty()) {
            if (conn.getRequestProperty(CorrelationFilter.HEADER_TRACE_ID) == null) {
                conn.setRequestProperty(CorrelationFilter.HEADER_TRACE_ID, traceId);
            }
            if (conn.getRequestProperty("X-Correlation-Id") == null) {
                conn.setRequestProperty("X-Correlation-Id", traceId);
            }
        }

        // Forward caller IP address via X-Forwarded-For
        if (conn.getRequestProperty("X-Forwarded-For") == null && clientExchange.getRemoteAddress() != null) {
            String remoteAddr = clientExchange.getRemoteAddress().getAddress() != null
                    ? clientExchange.getRemoteAddress().getAddress().getHostAddress()
                    : clientExchange.getRemoteAddress().getHostString();
            conn.setRequestProperty("X-Forwarded-For", remoteAddr);
        }

        // Forward body if present
        if (("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method))
                && body.length > 0) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }
        }

        // Receive response
        int responseCode;
        InputStream respStream = null;
        try {
            responseCode = conn.getResponseCode();
            if (responseCode >= 400) {
                respStream = conn.getErrorStream();
            } else {
                respStream = conn.getInputStream();
            }
            CIRCUIT_BREAKER.remove(hostPortKey); // reset circuit breaker on successful connection
        } catch (ConnectException e) {
            // Strictly connection refused / unreachable host - trip circuit breaker (REC-01)
            CIRCUIT_BREAKER.put(hostPortKey, System.currentTimeMillis() + CIRCUIT_BREAKER_COOLDOWN_MS);
            throw e;
        } catch (SocketTimeoutException e) {
            // Trip circuit breaker ONLY on connect timeout ("connect timed out"), NEVER on read timeouts or 5xx
            String msg = e.getMessage();
            if (msg != null && msg.toLowerCase(Locale.ROOT).contains("connect")) {
                CIRCUIT_BREAKER.put(hostPortKey, System.currentTimeMillis() + CIRCUIT_BREAKER_COOLDOWN_MS);
            }
            throw e;
        } catch (IOException e) {
            try {
                responseCode = conn.getResponseCode();
                respStream = conn.getErrorStream();
            } catch (Exception ex) {
                throw e;
            }
        }

        // Copy response headers
        Headers outgoingHeaders = clientExchange.getResponseHeaders();
        for (Map.Entry<String, List<String>> header : conn.getHeaderFields().entrySet()) {
            String name = header.getKey();
            if (name != null && !"Transfer-Encoding".equalsIgnoreCase(name)
                    && !"Content-Length".equalsIgnoreCase(name)) {
                if (CorrelationFilter.HEADER_TRACE_ID.equalsIgnoreCase(name)
                        || "X-Correlation-Id".equalsIgnoreCase(name)) {
                    outgoingHeaders.set(CorrelationFilter.HEADER_TRACE_ID,
                            traceId != null ? traceId : header.getValue().get(0));
                    outgoingHeaders.set("X-Correlation-Id", traceId != null ? traceId : header.getValue().get(0));
                } else {
                    for (String val : header.getValue()) {
                        outgoingHeaders.add(name, val);
                    }
                }
            }
        }

        applyCorsHeaders(clientExchange);
        byte[] respBytes = (respStream != null) ? readAllBytes(respStream) : new byte[0];
        clientExchange.sendResponseHeaders(responseCode, respBytes.length);

        if (respBytes.length > 0) {
            try (OutputStream os = clientExchange.getResponseBody()) {
                os.write(respBytes);
            }
        }

        logger.info("Gateway proxy completed: [{}] {} -> status={}", method, destinationUrlStr, responseCode);
    }

    /**
     * Reads all bytes from the provided input stream into a byte array.
     *
     * @param is The input stream to read.
     * @return The complete byte array.
     * @throws IOException If reading fails.
     */
    private byte[] readAllBytes(InputStream is) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] data = new byte[4096];
        int nRead;
        while ((nRead = is.read(data, 0, data.length)) != -1) {
            buffer.write(data, 0, nRead);
        }
        return buffer.toByteArray();
    }

    /**
     * Writes a direct JSON string response to the client.
     *
     * @param exchange     The active HTTP exchange.
     * @param statusCode   HTTP response status code.
     * @param responseJson JSON body payload.
     * @throws IOException If writing to the response body fails.
     */
    private void sendJson(HttpExchange exchange, int statusCode, String responseJson) throws IOException {
        byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        applyCorsHeaders(exchange);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    /**
     * Handles GET /api/v1/auth/me directly at the API Gateway edge.
     * <p>
     * Cryptographically validates caller JWT, extracts authenticated subject UUID
     * key,
     * resolves authoritative user profile, tenant membership, business roles, and
     * account
     * status from trusted database records, and returns a stable JSON contract.
     * </p>
     */
    private void handleAuthMe(HttpExchange exchange, String method, String path) throws IOException {
        exchange.getResponseHeaders().set("Cache-Control", "no-store, no-cache, must-revalidate");
        exchange.getResponseHeaders().set("Pragma", "no-cache");

        if (!"GET".equalsIgnoreCase(method)) {
            logger.warn("Invalid method [{}] for /api/v1/auth/me", method);
            exchange.getResponseHeaders().set("Allow", "GET");
            sendError(exchange, 405, "Method Not Allowed", "GATEWAY_METHOD_NOT_ALLOWED",
                    "HTTP method " + method + " is not allowed for " + path, path);
            return;
        }

        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        if (authHeader == null || authHeader.trim().isEmpty()) {
            logger.warn("Missing Authorization header for /api/v1/auth/me");
            sendError(exchange, 401, "Unauthorized", "GATEWAY_MISSING_AUTH",
                    "Missing Authorization header", path);
            return;
        }

        if (!authHeader.trim().regionMatches(true, 0, "Bearer ", 0, 7)) {
            logger.warn("Authorization header does not use Bearer scheme for /api/v1/auth/me");
            sendError(exchange, 401, "Unauthorized", "GATEWAY_MISSING_AUTH",
                    "Authorization header must use Bearer scheme", path);
            return;
        }

        SupabaseJwtValidator.VerifiedClaims claims;
        try {
            claims = SupabaseJwtValidator.validate(authHeader, config.getJwksClient(), config.getSupabaseJwtIssuer());
        } catch (JwtValidationException e) {
            logger.warn("Cryptographic JWT validation failed for /api/v1/auth/me: {}", e.getMessage());
            sendError(exchange, e.getStatusCode(), e.getError(), e.getErrorCode(), e.getMessage(), path);
            return;
        }

        UUID userUuid;
        try {
            userUuid = UUID.fromString(claims.getUserId());
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid UUID in JWT sub claim: {}", claims.getUserId());
            sendError(exchange, 401, "Unauthorized", "GATEWAY_MALFORMED_JWT",
                    "Invalid UUID format in sub claim", path);
            return;
        }

        IdentityResolutionResult resolution = config.getIdentityResolver().resolveIdentity(userUuid);
        if (!resolution.isSuccess()) {
            logger.warn("Authoritative identity resolution failed for user {}: {} ({})",
                    userUuid, resolution.getMessage(), resolution.getFailureReason());
            String failureReason = resolution.getFailureReason();
            String errorCode = "GATEWAY_" + failureReason.toUpperCase(Locale.ROOT);
            int statusCode = "database_error".equalsIgnoreCase(failureReason) ? 500 : 403;
            String errorTitle = "database_error".equalsIgnoreCase(failureReason) ? "Internal Server Error"
                    : "Forbidden";
            sendError(exchange, statusCode, errorTitle, errorCode, resolution.getMessage(), path);
            return;
        }

        ResolvedIdentity identity = resolution.getIdentity();
        logger.info("Successfully resolved authoritative identity for user {} (role: {}, tenant: {})",
                identity.getUserId(), identity.getBusinessRole(), identity.getTenantId());
        sendJson(exchange, 200, identity.toJson());
    }

    /**
     * Resolves the rate-limit subject.
     * <p>
     * Production / normal mode: verified JWT {@code sub} only. A client-sent
     * {@code X-User-Id} header is never trusted for the limiter key.
     * Explicit test persistence mode ({@code campx.persistence.mode=test}) may use
     * {@code X-User-Id} when there is no verified JWT — that path is not reachable
     * in production.
     * </p>
     */
    private String resolveRateLimitUserId(SupabaseJwtValidator.VerifiedClaims claims, HttpExchange exchange) {
        if (claims != null && claims.getUserId() != null && !claims.getUserId().trim().isEmpty()) {
            return claims.getUserId().trim();
        }
        // Test-mode-only fallback for headless rate-limit unit tests (auth often off).
        if (GatewayConfig.isTestPersistenceMode() && !config.isInternalAuthEnabled()) {
            String headerUser = exchange.getRequestHeaders().getFirst("X-User-Id");
            if (headerUser != null && !headerUser.trim().isEmpty()) {
                return headerUser.trim();
            }
        }
        return "anon";
    }

    private String resolveRateLimitTenantId(SupabaseJwtValidator.VerifiedClaims claims) {
        if (claims != null && claims.getTenantId() != null && !claims.getTenantId().trim().isEmpty()) {
            return claims.getTenantId().trim();
        }
        return "-";
    }

    private String resolveRateLimitCollegeRef(SupabaseJwtValidator.VerifiedClaims claims) {
        if (claims != null && claims.getCollegeId() != null && !claims.getCollegeId().trim().isEmpty()) {
            return claims.getCollegeId().trim();
        }
        return "unknown";
    }

    /**
     * HTTP 429 (too-many-requests) with Retry-After.
     * Body carries only a stable error code, plain message, and correlation reference.
     */
    private void sendRateLimited(HttpExchange exchange, String correlationId, int retryAfterSeconds) {
        try {
            String traceId = correlationId != null ? correlationId : "";
            String json = "{"
                    + "\"status\":429,"
                    + "\"errorCode\":\"GATEWAY_RATE_LIMITED\","
                    + "\"code\":\"GATEWAY_RATE_LIMITED\","
                    + "\"message\":\"Request rate limit exceeded for this route group. Retry after the indicated delay.\","
                    + "\"correlationId\":\"" + escapeJson(traceId) + "\""
                    + "}";
            byte[] bytes = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.getResponseHeaders().set("Retry-After", String.valueOf(Math.max(1, retryAfterSeconds)));
            applyCorsHeaders(exchange);
            if (!traceId.isEmpty()) {
                exchange.getResponseHeaders().set("X-Trace-Id", traceId);
            }
            exchange.sendResponseHeaders(429, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (IOException ioException) {
            logger.warn("Failed to send rate-limit response to client: {}", ioException.getMessage());
        }
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * Sends a standardized RFC 7807 JSON error response to the client.
     *
     * @param exchange  The active HTTP exchange.
     * @param status    HTTP status code.
     * @param error     Short error title.
     * @param errorCode Machine-readable error code.
     * @param message   Human-readable diagnostic message.
     * @param path      Request URI path.
     */
    private void sendError(HttpExchange exchange, int status, String error, String errorCode, String message,
            String path) {
        try {
            String traceId = LogContext.getTraceId();
            if (traceId == null || traceId.isEmpty()) {
                traceId = exchange.getResponseHeaders().getFirst("X-Trace-Id");
            }
            ErrorResponse errorResponse = new ErrorResponse(status, error, errorCode, message, path, traceId);
            byte[] bytes = errorResponse.toBytes();
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            if (path != null && path.contains("/auth/me")) {
                exchange.getResponseHeaders().set("Cache-Control", "no-store, no-cache, must-revalidate");
                exchange.getResponseHeaders().set("Pragma", "no-cache");
            }
            applyCorsHeaders(exchange);
            if (traceId != null && !traceId.isEmpty()) {
                exchange.getResponseHeaders().set("X-Trace-Id", traceId);
            }
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (IOException ioException) {
            logger.warn("Failed to send error response to client: {}", ioException.getMessage());
        }
    }

    /**
     * Injects strict origin-verified CORS headers for permitted frontend callers.
     */
    private void applyCorsHeaders(HttpExchange exchange) {
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin != null && !origin.trim().isEmpty()) {
            origin = origin.trim();
            java.util.List<String> allowed = config.getAllowedOrigins();
            if (allowed.contains(origin) || allowed.contains("*")) {
                exchange.getResponseHeaders().set("Access-Control-Allow-Origin", origin);
                exchange.getResponseHeaders().set("Access-Control-Allow-Credentials", "true");
                exchange.getResponseHeaders().add("Vary", "Origin");
            }
        }
    }

    /**
     * JDK 8 {@link HttpURLConnection#setRequestMethod(String)} rejects PATCH.
     * Fall back to reflection so IADM-01 identity updates can use PATCH.
     */
    private static void setHttpMethod(HttpURLConnection conn, String method) throws java.net.ProtocolException {
        try {
            conn.setRequestMethod(method);
        } catch (java.net.ProtocolException ex) {
            if (!"PATCH".equalsIgnoreCase(method)) {
                throw ex;
            }
            Class<?> type = conn.getClass();
            while (type != null) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField("method");
                    field.setAccessible(true);
                    field.set(conn, method);
                    return;
                } catch (NoSuchFieldException ignored) {
                    type = type.getSuperclass();
                } catch (IllegalAccessException accessEx) {
                    throw new java.net.ProtocolException("Unable to force HTTP method PATCH: " + accessEx.getMessage());
                }
            }
            throw ex;
        }
    }
}
