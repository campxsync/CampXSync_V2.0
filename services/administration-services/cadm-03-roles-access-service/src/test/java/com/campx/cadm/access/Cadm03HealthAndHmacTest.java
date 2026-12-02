package com.campx.cadm.access;

import com.campx.cadm.access.controller.Cadm03Controller;
import com.campx.cadm.access.server.Cadm03Server;
import com.campx.cadm.access.service.Cadm03DomainService;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class Cadm03HealthAndHmacTest {
    private Cadm03Server server;
    private int port;

    @Before
    public void setUp() throws Exception {
        System.setProperty("campx.internal.auth.enabled", "true");
        System.setProperty("campx.internal.secret", "cadm03-test-secret-key-32chars!!");
        port = freePort();
        server = new Cadm03Server(new Cadm03Controller(new Cadm03DomainService()), port);
        server.start();
    }

    @After
    public void tearDown() {
        if (server != null) server.stop();
        System.clearProperty("campx.internal.auth.enabled");
        System.clearProperty("campx.internal.secret");
    }

    @Test
    public void healthIsOpenWithoutSignature() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/v1/cadm/03/health")
                .openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        Assert.assertEquals(200, conn.getResponseCode());
        String body = read(conn);
        Assert.assertTrue(body.contains("cadm-03-roles-access-service"));
        Assert.assertTrue(body.contains("8109") || body.contains("\"status\":\"UP\""));
    }

    @Test
    public void overviewWithoutGatewaySignatureIsRefused() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/v1/cadm/03/overview")
                .openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        int code = conn.getResponseCode();
        Assert.assertTrue("expected 401/403 without signature, got " + code, code == 401 || code == 403);
        String body = readError(conn);
        Assert.assertTrue(body.contains("CADM03_") || body.contains("not authorized") || body.contains("detail"));
    }

    private static int freePort() throws Exception {
        ServerSocket ss = new ServerSocket(0);
        int p = ss.getLocalPort();
        ss.close();
        return p;
    }

    private static String read(HttpURLConnection conn) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        return sb.toString();
    }

    private static String readError(HttpURLConnection conn) throws Exception {
        try {
            return read(conn);
        } catch (Exception e) {
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString();
        }
    }
}