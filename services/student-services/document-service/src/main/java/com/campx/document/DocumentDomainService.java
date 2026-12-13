package com.campx.document;

import com.campx.document.intelligence.DocumentIntelligenceService;
import com.campx.document.persistence.DocumentPersistence;
import com.campx.document.security.ControlledMalwareScanAdapter;
import com.campx.document.security.DelegationPort;
import com.campx.document.security.FailClosedDelegationPort;
import com.campx.document.security.MalwareScanException;
import com.campx.document.security.MalwareScanPort;
import com.campx.document.security.SignedDownloadTokenService;
import com.campx.document.storage.DocumentObjectStorage;
import com.campx.document.storage.DocumentStorageConfig;
import com.campx.document.storage.DocumentStorageException;
import com.campx.document.storage.FakeDocumentObjectStorage;
import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;
import com.campx.logger.api.AuditEvent;
import com.campx.logger.api.FlowTracker;
import com.campx.logger.context.LogContext;

import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Domain service for Student Document Management (STM-06).
 * Enforces business rules, RBAC, tenant isolation, audit logging, and intelligence publication.
 */
public class DocumentDomainService {

    public static final String SCHEMA_VERSION = "1.0.0";
    public static final String DOCUMENT_TYPE_CONFIGURED = "student.document_type.configured.v1";
    public static final String DOCUMENT_REQUIREMENT_DEFINED = "student.document_requirement.defined.v1";
    public static final String DOCUMENT_UPLOADED = "student.document.uploaded.v1";
    public static final String DOCUMENT_VERIFIED = "student.document.verified.v1";
    public static final String DOCUMENT_ACCESSED = "student.document.accessed.v1";
    public static final String DOCUMENT_METADATA_UPDATED = "student.document.metadata_updated.v1";
    public static final String DOCUMENT_REVERIFICATION_REQUESTED = "student.document.reverification_requested.v1";

    public static final Set<String> ALLOWED_MIME_TYPES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("application/pdf", "image/jpeg", "image/png", "image/webp")));
    public static final long MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024L; // 10MB
    public static final long SIGNED_URL_TTL_SECONDS = 300L;

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(DocumentDomainService.class);
    private static final Set<String> ALLOWED_CLASSIFICATIONS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("PUBLIC", "INTERNAL", "CONFIDENTIAL", "RESTRICTED")));
    public static final String CADM07_DOCUMENT_TYPE_CODE = "CADM07_EVIDENCE";
    public static final String CADM07_MODULE = "CADM07";
    /** Stored classification must satisfy doc.ck_*_classification; CADM-07 identity is type/module. */
    public static final String CADM07_STORED_CLASSIFICATION = "RESTRICTED";
    public static final long CADM07_ZIP_MAX_BYTES = 50L * 1024L * 1024L;
    public static final int CADM07_ZIP_MAX_FILES = 100;
    public static final long CADM07_ZIP_TTL_SECONDS = 300L;
    public static final String LEGAL_HOLD_RELATION = "LEGAL_HOLD";
    public static final Set<String> ALLOWED_STAGES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("ADMISSION", "ENROLLMENT", "ANNUAL_PROGRESSION", "EXAMINATION", "GRADUATION")));
    private static final Set<String> BLOCKED_EXTENSIONS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList("exe", "bat", "cmd", "com", "dll", "scr", "js", "msi", "sh", "ps1", "vbs")));

    public static final String DELEGATION_APPROVE_KEY = "STM-06.DOCUMENTS.A";
    public static final String NOTIFICATION_DOCUMENT_EXPIRING = "DOCUMENT_EXPIRING";
    public static final int DEFAULT_EXPIRY_WINDOW_DAYS = 30;

    /** STM-06-EN-003 malware lifecycle states (document_links.relation). */
    public static final String SCAN_PENDING = "PENDING_SCAN";
    public static final String SCAN_SCANNING = "SCANNING";
    public static final String SCAN_CLEAN = "CLEAN";
    public static final String SCAN_INFECTED = "INFECTED";
    public static final String SCAN_FAILED = "SCAN_FAILED";
    /** Legacy CLEAN marker retained for already-persisted rows. */
    public static final String SCAN_CLEAN_LEGACY = "MALWARE_SCAN_PASSED";
    public static final String SCAN_INFECTED_LEGACY = "MALWARE_SCAN_QUARANTINED";

    private final DocumentPersistence persistence;
    private final DocumentIntelligenceService intelligenceService;
    private final MalwareScanPort malwareScanAdapter;
    private final SignedDownloadTokenService signedDownloadTokenService;
    private final DocumentObjectStorage objectStorage;
    private final DelegationPort delegationPort;
    private final ConcurrentHashMap<UUID, Object> scanLocks = new ConcurrentHashMap<UUID, Object>();
    private final AtomicLong scanEventClock = new AtomicLong();

    public DocumentDomainService(DocumentPersistence persistence, DocumentIntelligenceService intelligenceService) {
        this(persistence, intelligenceService, new ControlledMalwareScanAdapter(),
                new SignedDownloadTokenService(null), new FakeDocumentObjectStorage(DocumentStorageConfig.DEFAULT_BUCKET, false),
                new FailClosedDelegationPort());
    }

    public DocumentDomainService(DocumentPersistence persistence,
                                 DocumentIntelligenceService intelligenceService,
                                 ControlledMalwareScanAdapter malwareScanAdapter,
                                 SignedDownloadTokenService signedDownloadTokenService) {
        this(persistence, intelligenceService, malwareScanAdapter, signedDownloadTokenService,
                new FakeDocumentObjectStorage(DocumentStorageConfig.DEFAULT_BUCKET, false),
                new FailClosedDelegationPort());
    }

    public DocumentDomainService(DocumentPersistence persistence,
                                 DocumentIntelligenceService intelligenceService,
                                 ControlledMalwareScanAdapter malwareScanAdapter,
                                 SignedDownloadTokenService signedDownloadTokenService,
                                 DocumentObjectStorage objectStorage) {
        this(persistence, intelligenceService, malwareScanAdapter, signedDownloadTokenService, objectStorage,
                new FailClosedDelegationPort());
    }

    public DocumentDomainService(DocumentPersistence persistence,
                                 DocumentIntelligenceService intelligenceService,
                                 ControlledMalwareScanAdapter malwareScanAdapter,
                                 SignedDownloadTokenService signedDownloadTokenService,
                                 DocumentObjectStorage objectStorage,
                                 DelegationPort delegationPort) {
        this.persistence = Objects.requireNonNull(persistence, "persistence");
        this.intelligenceService = intelligenceService == null ? new DocumentIntelligenceService() : intelligenceService;
        this.malwareScanAdapter = malwareScanAdapter == null ? new ControlledMalwareScanAdapter() : malwareScanAdapter;
        this.signedDownloadTokenService = signedDownloadTokenService == null
                ? new SignedDownloadTokenService(null) : signedDownloadTokenService;
        this.objectStorage = objectStorage == null
                ? new FakeDocumentObjectStorage(DocumentStorageConfig.DEFAULT_BUCKET, false) : objectStorage;
        this.delegationPort = delegationPort == null ? new FailClosedDelegationPort() : delegationPort;
    }

    /**
     * Entity representing a document type configuration in doc.document_types.
     */
    public static class DocumentType {
        public final UUID id;
        public final UUID tenantId;
        public final String code;
        public final String name;
        public final String category;
        public final String module;
        public final String defaultClassification;
        public final boolean requiresSignature;
        public final String retentionPolicyCode;
        public final boolean isActive;
        public final Instant createdAt;
        public final Instant updatedAt;
        public final UUID createdBy;
        public final UUID updatedBy;
        public final int rowVersion;

        public DocumentType(UUID id, UUID tenantId, String code, String name, String category,
                            String module, String defaultClassification, boolean requiresSignature,
                            String retentionPolicyCode, boolean isActive, Instant createdAt,
                            Instant updatedAt, UUID createdBy, UUID updatedBy, int rowVersion) {
            this.id = id;
            this.tenantId = tenantId;
            this.code = code;
            this.name = name;
            this.category = category;
            this.module = module;
            this.defaultClassification = defaultClassification;
            this.requiresSignature = requiresSignature;
            this.retentionPolicyCode = retentionPolicyCode;
            this.isActive = isActive;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.createdBy = createdBy;
            this.updatedBy = updatedBy;
            this.rowVersion = rowVersion;
        }
    }

    /**
     * Request payload to configure a new document type (STM-06-US-001).
     */
    public static class ConfigureDocumentTypeRequest {
        public String code;
        public String name;
        public String category;
        public String module;
        public String defaultClassification;
        public Boolean requiresSignature;
        public String retentionPolicyCode;
        public Boolean isActive;
    }

    /**
     * Request payload to update an existing document type.
     */
    public static class UpdateDocumentTypeRequest {
        public String name;
        public String category;
        public String module;
        public String defaultClassification;
        public Boolean requiresSignature;
        public String retentionPolicyCode;
        public Boolean isActive;
    }

    /**
     * Entity representing a stage/programme document requirement in doc.stage_document_requirements (STM-06-US-002).
     */
    public static class StageDocumentRequirement {
        public final UUID id;
        public final UUID tenantId;
        public final UUID programId;
        public final String programCode;
        public final String programName;
        public final String academicStage;
        public final UUID documentTypeId;
        public final String documentTypeCode;
        public final String documentTypeName;
        public final boolean isMandatory;
        public final int minCount;
        public final Integer maxCount;
        public final Integer submissionDeadlineDays;
        public final String description;
        public final boolean isActive;
        public final Instant createdAt;
        public final Instant updatedAt;
        public final UUID createdBy;
        public final UUID updatedBy;
        public final int rowVersion;

        public StageDocumentRequirement(UUID id, UUID tenantId, UUID programId, String programCode,
                                        String programName, String academicStage, UUID documentTypeId,
                                        String documentTypeCode, String documentTypeName, boolean isMandatory,
                                        int minCount, Integer maxCount, Integer submissionDeadlineDays,
                                        String description, boolean isActive, Instant createdAt,
                                        Instant updatedAt, UUID createdBy, UUID updatedBy, int rowVersion) {
            this.id = id;
            this.tenantId = tenantId;
            this.programId = programId;
            this.programCode = programCode;
            this.programName = programName;
            this.academicStage = academicStage;
            this.documentTypeId = documentTypeId;
            this.documentTypeCode = documentTypeCode;
            this.documentTypeName = documentTypeName;
            this.isMandatory = isMandatory;
            this.minCount = minCount;
            this.maxCount = maxCount;
            this.submissionDeadlineDays = submissionDeadlineDays;
            this.description = description;
            this.isActive = isActive;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.createdBy = createdBy;
            this.updatedBy = updatedBy;
            this.rowVersion = rowVersion;
        }
    }

    /**
     * Request payload to define a stage document requirement (STM-06-US-002).
     */
    public static class DefineStageRequirementRequest {
        public UUID programId;
        public String academicStage;
        public UUID documentTypeId;
        public Boolean isMandatory;
        public Integer minCount;
        public Integer maxCount;
        public Integer submissionDeadlineDays;
        public String description;
        public Boolean isActive;
    }

    /**
     * Request payload to update an existing stage document requirement.
     */
    public static class UpdateStageRequirementRequest {
        public Boolean isMandatory;
        public Integer minCount;
        public Integer maxCount;
        public Integer submissionDeadlineDays;
        public String description;
        public Boolean isActive;
    }

    /**
     * Entity representing a student document instance in doc.documents (STM-06-US-003).
     */
    public static class StudentDocument {
        public final UUID id;
        public final UUID tenantId;
        public final UUID collegeId;
        public final UUID documentTypeId;
        public final String documentTypeCode;
        public final String documentTypeName;
        public final String title;
        public final String classification;
        public final String status;
        public final UUID ownerId;
        public final String storageBucket;
        public final String storagePath;
        public final String mimeType;
        public final long sizeBytes;
        public final String checksumSha256;
        public final int currentVersionNo;
        public final Instant createdAt;
        public final Instant updatedAt;
        public final UUID createdBy;
        public final UUID updatedBy;
        public final int rowVersion;
        public final String latestVerificationResult;
        public final String latestVerificationCode;
        public final Instant latestVerifiedAt;
        public final Instant expiresAt;
        public final String retentionPolicyCode;

        public StudentDocument(UUID id, UUID tenantId, UUID collegeId, UUID documentTypeId,
                               String documentTypeCode, String documentTypeName, String title,
                               String classification, String status, UUID ownerId,
                               String storageBucket, String storagePath, String mimeType,
                               long sizeBytes, String checksumSha256, int currentVersionNo,
                               Instant createdAt, Instant updatedAt, UUID createdBy,
                               UUID updatedBy, int rowVersion) {
            this(id, tenantId, collegeId, documentTypeId, documentTypeCode, documentTypeName,
                 title, classification, status, ownerId, storageBucket, storagePath, mimeType,
                 sizeBytes, checksumSha256, currentVersionNo, createdAt, updatedAt, createdBy,
                 updatedBy, rowVersion, null, null, null, null, null);
        }

        public StudentDocument(UUID id, UUID tenantId, UUID collegeId, UUID documentTypeId,
                               String documentTypeCode, String documentTypeName, String title,
                               String classification, String status, UUID ownerId,
                               String storageBucket, String storagePath, String mimeType,
                               long sizeBytes, String checksumSha256, int currentVersionNo,
                               Instant createdAt, Instant updatedAt, UUID createdBy,
                               UUID updatedBy, int rowVersion,
                               String latestVerificationResult, String latestVerificationCode,
                               Instant latestVerifiedAt) {
            this(id, tenantId, collegeId, documentTypeId, documentTypeCode, documentTypeName,
                 title, classification, status, ownerId, storageBucket, storagePath, mimeType,
                 sizeBytes, checksumSha256, currentVersionNo, createdAt, updatedAt, createdBy,
                 updatedBy, rowVersion, latestVerificationResult, latestVerificationCode,
                 latestVerifiedAt, null, null);
        }

        public StudentDocument(UUID id, UUID tenantId, UUID collegeId, UUID documentTypeId,
                               String documentTypeCode, String documentTypeName, String title,
                               String classification, String status, UUID ownerId,
                               String storageBucket, String storagePath, String mimeType,
                               long sizeBytes, String checksumSha256, int currentVersionNo,
                               Instant createdAt, Instant updatedAt, UUID createdBy,
                               UUID updatedBy, int rowVersion,
                               String latestVerificationResult, String latestVerificationCode,
                               Instant latestVerifiedAt, Instant expiresAt, String retentionPolicyCode) {
            this.id = id;
            this.tenantId = tenantId;
            this.collegeId = collegeId;
            this.documentTypeId = documentTypeId;
            this.documentTypeCode = documentTypeCode;
            this.documentTypeName = documentTypeName;
            this.title = title;
            this.classification = classification;
            this.status = status;
            this.ownerId = ownerId;
            this.storageBucket = storageBucket;
            this.storagePath = storagePath;
            this.mimeType = mimeType;
            this.sizeBytes = sizeBytes;
            this.checksumSha256 = checksumSha256;
            this.currentVersionNo = currentVersionNo;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.createdBy = createdBy;
            this.updatedBy = updatedBy;
            this.rowVersion = rowVersion;
            this.latestVerificationResult = latestVerificationResult;
            this.latestVerificationCode = latestVerificationCode;
            this.latestVerifiedAt = latestVerifiedAt;
            this.expiresAt = expiresAt;
            this.retentionPolicyCode = retentionPolicyCode;
        }
    }

    /**
     * Entity representing regulatory access log in doc.document_deliveries (STM-06-US-006).
     */
    public static class DocumentAccessLog {
        public final UUID id;
        public final UUID tenantId;
        public final UUID documentId;
        public final String channel;
        public final String status;
        public final String clientIp;
        public final Instant deliveredAt;
        public final Instant createdAt;
        public final UUID createdBy;

        public DocumentAccessLog(UUID id, UUID tenantId, UUID documentId, String channel,
                                 String status, String clientIp, Instant deliveredAt,
                                 Instant createdAt, UUID createdBy) {
            this.id = id;
            this.tenantId = tenantId;
            this.documentId = documentId;
            this.channel = channel;
            this.status = status;
            this.clientIp = clientIp;
            this.deliveredAt = deliveredAt;
            this.createdAt = createdAt;
            this.createdBy = createdBy;
        }
    }

    /**
     * Retention calculation details for a document (STM-06-US-006).
     */
    public static class RetentionInfo {
        public final String retentionPolicyCode;
        public final Instant retentionCutoff;
        public final boolean isExpired;
        public final boolean isExpiringSoon;
        public final Instant expiresAt;

        public RetentionInfo(String retentionPolicyCode, Instant retentionCutoff, boolean isExpired, boolean isExpiringSoon, Instant expiresAt) {
            this.retentionPolicyCode = retentionPolicyCode;
            this.retentionCutoff = retentionCutoff;
            this.isExpired = isExpired;
            this.isExpiringSoon = isExpiringSoon;
            this.expiresAt = expiresAt;
        }
    }

    /**
     * Persisted in-app notification for registrar document expiry (STM-06-US-015).
     * Stored in {@code doc.document_expiry_notifications}. Not email/SMS/push.
     */
    public static class DocumentExpiryNotification {
        public final UUID id;
        public final UUID tenantId;
        public final UUID userId;
        public final String type;
        public final UUID documentId;
        public final Instant expiresAt;
        public final boolean read;
        public final Instant createdAt;

        public DocumentExpiryNotification(UUID id, UUID tenantId, UUID userId, String type,
                                        UUID documentId, Instant expiresAt, boolean read, Instant createdAt) {
            this.id = id;
            this.tenantId = tenantId;
            this.userId = userId;
            this.type = type;
            this.documentId = documentId;
            this.expiresAt = expiresAt;
            this.read = read;
            this.createdAt = createdAt;
        }
    }

    /**
     * Entity representing a document version in doc.document_versions (STM-06-US-003).
     */
    public static class DocumentVersion {
        public final UUID id;
        public final UUID tenantId;
        public final UUID documentId;
        public final int versionNo;
        public final String storagePath;
        public final long sizeBytes;
        public final String checksumSha256;
        public final String changeNote;
        public final Instant createdAt;
        public final UUID createdBy;

        public DocumentVersion(UUID id, UUID tenantId, UUID documentId, int versionNo,
                               String storagePath, long sizeBytes, String checksumSha256,
                               String changeNote, Instant createdAt, UUID createdBy) {
            this.id = id;
            this.tenantId = tenantId;
            this.documentId = documentId;
            this.versionNo = versionNo;
            this.storagePath = storagePath;
            this.sizeBytes = sizeBytes;
            this.checksumSha256 = checksumSha256;
            this.changeNote = changeNote;
            this.createdAt = createdAt;
            this.createdBy = createdBy;
        }
    }

    /**
     * Entity representing a document link in doc.document_links (STM-06-US-003).
     */
    public static class DocumentLink {
        public final UUID id;
        public final UUID tenantId;
        public final UUID documentId;
        public final String entityType;
        public final UUID entityId;
        public final String relation;
        public final Instant createdAt;
        public final UUID createdBy;

        public DocumentLink(UUID id, UUID tenantId, UUID documentId, String entityType,
                            UUID entityId, String relation, Instant createdAt, UUID createdBy) {
            this.id = id;
            this.tenantId = tenantId;
            this.documentId = documentId;
            this.entityType = entityType;
            this.entityId = entityId;
            this.relation = relation;
            this.createdAt = createdAt;
            this.createdBy = createdBy;
        }
    }

    /**
     * Request payload to upload a student document instance (STM-06-US-003).
     */
    public static class UploadStudentDocumentRequest {
        public UUID studentId;
        public UUID collegeId;
        public UUID documentTypeId;
        public UUID stageRequirementId;
        public String title;
        public String mimeType;
        public Long sizeBytes;
        public String fileName;
        public String changeNote;
        public String checksumSha256;
        /** Optional Base64 file bytes (STM-06-EN-002). Required when object storage is configured. */
        public String contentBase64;
        public Instant expiresAt;
    }

    public static class DocumentDownloadPayload {
        public final byte[] bytes;
        public final String mimeType;
        public final String fileName;
        public final String storagePath;
        public final UUID documentId;

        public DocumentDownloadPayload(UUID documentId, String storagePath, String mimeType,
                                       String fileName, byte[] bytes) {
            this.documentId = documentId;
            this.storagePath = storagePath;
            this.mimeType = mimeType;
            this.fileName = fileName;
            this.bytes = bytes;
        }
    }

    /**
     * Checklist item associating a stage requirement with student submissions.
     */
    public static class StudentChecklistItem {
        public final StageDocumentRequirement requirement;
        public final List<StudentDocument> submittedDocuments;
        public final String status; // PENDING, SUBMITTED

        public StudentChecklistItem(StageDocumentRequirement requirement,
                                    List<StudentDocument> submittedDocuments,
                                    String status) {
            this.requirement = requirement;
            this.submittedDocuments = submittedDocuments != null ? submittedDocuments : Collections.<StudentDocument>emptyList();
            this.status = status;
        }
    }

    /**
     * Entity representing a document verification record in doc.verifications (STM-06-US-004).
     */
    public static class DocumentVerificationRecord {
        public final UUID id;
        public final UUID tenantId;
        public final UUID documentId;
        public final String entityType;
        public final UUID entityId;
        public final String verificationCode;
        public final String result;
        public final String notes;
        public final Instant verifiedAt;
        public final Instant createdAt;
        public final UUID createdBy;

        public DocumentVerificationRecord(UUID id, UUID tenantId, UUID documentId, String entityType,
                                          UUID entityId, String verificationCode, String result,
                                          String notes, Instant verifiedAt, Instant createdAt, UUID createdBy) {
            this.id = id;
            this.tenantId = tenantId;
            this.documentId = documentId;
            this.entityType = entityType;
            this.entityId = entityId;
            this.verificationCode = verificationCode;
            this.result = result;
            this.notes = notes;
            this.verifiedAt = verifiedAt;
            this.createdAt = createdAt;
            this.createdBy = createdBy;
        }
    }

    /**
     * Request payload to record a verification decision for a document (STM-06-US-004).
     */
    public static class VerificationDecisionRequest {
        public String decision; // APPROVE or REJECT
        public String verificationCode;
        public String rejectionReason;
        public String verificationNotes;
    }

    /**
     * Queue item for institutional officers reviewing student submissions (STM-06-US-004).
     */
    public static class VerificationQueueItem {
        public final UUID documentId;
        public final UUID tenantId;
        public final UUID collegeId;
        public final UUID studentId;
        public final String studentName;
        public final UUID documentTypeId;
        public final String documentTypeCode;
        public final String documentTypeName;
        public final String title;
        public final String classification;
        public final String status;
        public final String mimeType;
        public final long sizeBytes;
        public final String checksumSha256;
        public final String storagePath;
        public final int currentVersionNo;
        public final Instant submittedAt;
        public final String latestVerificationResult;
        public final String latestVerificationCode;
        public final Instant latestVerifiedAt;

        public VerificationQueueItem(UUID documentId, UUID tenantId, UUID collegeId, UUID studentId,
                                     String studentName, UUID documentTypeId, String documentTypeCode,
                                     String documentTypeName, String title, String classification,
                                     String status, String mimeType, long sizeBytes, String checksumSha256,
                                     String storagePath, int currentVersionNo, Instant submittedAt,
                                     String latestVerificationResult, String latestVerificationCode,
                                     Instant latestVerifiedAt) {
            this.documentId = documentId;
            this.tenantId = tenantId;
            this.collegeId = collegeId;
            this.studentId = studentId;
            this.studentName = studentName;
            this.documentTypeId = documentTypeId;
            this.documentTypeCode = documentTypeCode;
            this.documentTypeName = documentTypeName;
            this.title = title;
            this.classification = classification;
            this.status = status;
            this.mimeType = mimeType;
            this.sizeBytes = sizeBytes;
            this.checksumSha256 = checksumSha256;
            this.storagePath = storagePath;
            this.currentVersionNo = currentVersionNo;
            this.submittedAt = submittedAt;
            this.latestVerificationResult = latestVerificationResult;
            this.latestVerificationCode = latestVerificationCode;
            this.latestVerifiedAt = latestVerifiedAt;
        }
    }

    /**
     * Request payload to resubmit a rejected student document with an updated version (STM-06-US-005).
     */
    public static class ResubmitDocumentRequest {
        public String storagePath;
        public Long sizeBytes;
        public String mimeType;
        public String fileName;
        public String checksumSha256;
        public String changeNote;
        /** Required when object storage is configured (same contract as initial upload). */
        public String contentBase64;
    }

    /**
     * Registrar correction payload for student document metadata (STM-06-US-006).
     */
    public static class UpdateDocumentMetadataRequest {
        public String title;
        public String classification;
        public Instant expiresAt;
        /** When true, {@link #expiresAt} (including null) is applied. */
        public boolean expiresAtSpecified;
        public UUID documentTypeId;
        public String correctionNote;
    }

    /**
     * STM-06-US-001: Configure document types.
     * Accessible by College Admin / Registrar.
     */
    public DocumentType configureDocumentType(Actor actor, ConfigureDocumentTypeRequest req) {
        requireCaller(actor);
        requireAdmin(actor);

        if (req == null) {
            throw new DocumentException(422, "PAYLOAD_REQUIRED", "Document type configuration payload is required");
        }

        String code = req.code == null ? "" : req.code.trim().toUpperCase();
        if (code.isEmpty()) {
            throw new DocumentException(422, "DOCUMENT_TYPE_CODE_REQUIRED", "Document type code is required");
        }
        if (code.length() > 50) {
            throw new DocumentException(422, "DOCUMENT_TYPE_CODE_TOO_LONG", "Document type code must not exceed 50 characters");
        }
        if (!code.matches("^[A-Z0-9_-]+$")) {
            throw new DocumentException(422, "INVALID_DOCUMENT_TYPE_CODE", "Code must contain only uppercase letters, numbers, hyphens, and underscores");
        }

        String name = req.name == null ? "" : req.name.trim();
        if (name.isEmpty() || name.length() < 2 || name.length() > 150) {
            throw new DocumentException(422, "DOCUMENT_TYPE_NAME_INVALID", "Document type name must be between 2 and 150 characters");
        }

        String classification = req.defaultClassification == null ? "INTERNAL" : req.defaultClassification.trim().toUpperCase();
        if (!ALLOWED_CLASSIFICATIONS.contains(classification)) {
            throw new DocumentException(422, "INVALID_CLASSIFICATION",
                    "Classification must be one of: PUBLIC, INTERNAL, CONFIDENTIAL, RESTRICTED");
        }

        String category = req.category == null ? "GENERAL" : req.category.trim().toUpperCase();
        String module = req.module == null || req.module.trim().isEmpty() ? "STUDENT" : req.module.trim().toUpperCase();
        boolean requiresSignature = req.requiresSignature != null && req.requiresSignature;
        String retentionPolicyCode = req.retentionPolicyCode == null || req.retentionPolicyCode.trim().isEmpty()
                ? "RET_STANDARD" : req.retentionPolicyCode.trim().toUpperCase();
        boolean isActive = req.isActive == null || req.isActive;

        FlowTracker tracker = logger.flow("configure-document-type", actor.getCorrelationId());
        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        LogContext.setUserRole(actor.getRole());

        try {
            logger.info("Attempting to configure document type: tenantId={} code='{}' name='{}'",
                    actor.getTenantId(), code, name);

            // Check duplicate code in same tenant
            DocumentType existing = persistence.findDocumentTypeByCode(actor, code);
            if (existing != null) {
                logger.warn("Duplicate document type code rejected: tenantId={} code='{}'", actor.getTenantId(), code);
                throw new DocumentException(409, "DUPLICATE_DOCUMENT_TYPE_CODE",
                        "A document type with code '" + code + "' already exists in this institution");
            }

            Instant now = Instant.now();
            UUID docTypeId = UUID.randomUUID();
            DocumentType docType = new DocumentType(
                    docTypeId,
                    actor.getTenantId(),
                    code,
                    name,
                    category,
                    module,
                    classification,
                    requiresSignature,
                    retentionPolicyCode,
                    isActive,
                    now,
                    now,
                    actor.getUserId(),
                    null,
                    1
            );

            persistence.saveDocumentType(actor, docType);
            logger.info("Successfully configured document type: id={} code='{}'", docTypeId, code);

            AuditEvent audit = AuditEvent.builder()
                    .action("document_type.configured")
                    .tenantId(actor.getTenantId().toString())
                    .principalId(actor.getUserId() != null ? actor.getUserId().toString() : null)
                    .principalRole(actor.getRole())
                    .resourceType("DOCUMENT_TYPE")
                    .resourceId(docTypeId.toString())
                    .correlationId(actor.getCorrelationId())
                    .status("SUCCESS")
                    .severity("INFO")
                    .description("Configured document type code=" + code + " name=" + name)
                    .build();
            logger.audit(audit);

            intelligenceService.publishDocumentTypeConfigured(actor, docType);
            return docType;
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            LogContext.clear();
        }
    }

    /**
     * Lists configured document types for the institution.
     */
    public List<DocumentType> listDocumentTypes(Actor actor, String category, Boolean activeOnly) {
        requireCaller(actor);
        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        try {
            return persistence.listDocumentTypes(actor, category, activeOnly);
        } finally {
            LogContext.clear();
        }
    }

    /**
     * Retrieves a single document type by ID.
     */
    public DocumentType getDocumentType(Actor actor, UUID id) {
        requireCaller(actor);
        if (id == null) {
            throw new DocumentException(422, "DOCUMENT_TYPE_ID_REQUIRED", "Document type ID is required");
        }
        DocumentType dt = persistence.findDocumentTypeById(actor, id);
        if (dt == null) {
            throw new DocumentException(404, "DOCUMENT_TYPE_NOT_FOUND", "Document type not found");
        }
        return dt;
    }

    /**
     * Updates an existing document type.
     */
    public DocumentType updateDocumentType(Actor actor, UUID id, UpdateDocumentTypeRequest req) {
        requireCaller(actor);
        requireAdmin(actor);

        if (id == null) {
            throw new DocumentException(422, "DOCUMENT_TYPE_ID_REQUIRED", "Document type ID is required");
        }
        if (req == null) {
            throw new DocumentException(422, "PAYLOAD_REQUIRED", "Update payload is required");
        }

        DocumentType existing = persistence.findDocumentTypeById(actor, id);
        if (existing == null) {
            throw new DocumentException(404, "DOCUMENT_TYPE_NOT_FOUND", "Document type not found");
        }

        String name = req.name == null || req.name.trim().isEmpty() ? existing.name : req.name.trim();
        String category = req.category == null ? existing.category : req.category.trim().toUpperCase();
        String module = req.module == null ? existing.module : req.module.trim().toUpperCase();
        String classification = req.defaultClassification == null ? existing.defaultClassification : req.defaultClassification.trim().toUpperCase();
        if (!ALLOWED_CLASSIFICATIONS.contains(classification)) {
            throw new DocumentException(422, "INVALID_CLASSIFICATION",
                    "Classification must be one of: PUBLIC, INTERNAL, CONFIDENTIAL, RESTRICTED");
        }

        boolean requiresSig = req.requiresSignature != null ? req.requiresSignature : existing.requiresSignature;
        String retention = req.retentionPolicyCode == null ? existing.retentionPolicyCode : req.retentionPolicyCode.trim().toUpperCase();
        boolean active = req.isActive != null ? req.isActive : existing.isActive;

        DocumentType updated = new DocumentType(
                existing.id,
                existing.tenantId,
                existing.code,
                name,
                category,
                module,
                classification,
                requiresSig,
                retention,
                active,
                existing.createdAt,
                Instant.now(),
                existing.createdBy,
                actor.getUserId(),
                existing.rowVersion + 1
        );

        persistence.updateDocumentType(actor, updated);

        AuditEvent audit = AuditEvent.builder()
                .action("document_type.updated")
                .tenantId(actor.getTenantId().toString())
                .principalId(actor.getUserId() != null ? actor.getUserId().toString() : null)
                .principalRole(actor.getRole())
                .resourceType("DOCUMENT_TYPE")
                .resourceId(id.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Updated document type code=" + existing.code)
                .build();
        logger.audit(audit);

        intelligenceService.publishDocumentTypeConfigured(actor, updated);
        return updated;
    }

    /**
     * STM-06-US-002: Define mandatory and optional document requirements per academic stage and programme.
     * Accessible by College Admin / Registrar.
     */
    public StageDocumentRequirement defineStageRequirement(Actor actor, DefineStageRequirementRequest req) {
        requireCaller(actor);
        requireAdmin(actor);

        if (req == null) {
            throw new DocumentException(422, "PAYLOAD_REQUIRED", "Stage document requirement payload is required");
        }

        if (req.academicStage == null || req.academicStage.trim().isEmpty()) {
            throw new DocumentException(422, "ACADEMIC_STAGE_REQUIRED", "Academic stage is required");
        }
        String stage = req.academicStage.trim().toUpperCase();
        if (!ALLOWED_STAGES.contains(stage)) {
            throw new DocumentException(422, "INVALID_ACADEMIC_STAGE",
                    "Academic stage must be one of: ADMISSION, ENROLLMENT, ANNUAL_PROGRESSION, EXAMINATION, GRADUATION");
        }

        if (req.documentTypeId == null) {
            throw new DocumentException(422, "DOCUMENT_TYPE_ID_REQUIRED", "Document type ID is required");
        }

        DocumentType docType = persistence.findDocumentTypeById(actor, req.documentTypeId);
        if (docType == null) {
            throw new DocumentException(404, "DOCUMENT_TYPE_NOT_FOUND", "Referenced document type does not exist in this institution");
        }

        int minCount = req.minCount == null ? 1 : req.minCount;
        if (minCount < 0) {
            throw new DocumentException(422, "INVALID_MIN_COUNT", "Minimum count cannot be negative");
        }
        Integer maxCount = req.maxCount == null ? Integer.valueOf(minCount > 0 ? minCount : 1) : req.maxCount;
        if (maxCount != null && maxCount < minCount) {
            throw new DocumentException(422, "INVALID_MAX_COUNT", "Maximum count cannot be less than minimum count");
        }

        FlowTracker tracker = logger.flow("define-stage-requirement", actor.getCorrelationId());
        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        LogContext.setUserRole(actor.getRole());

        try {
            logger.info("Attempting to define stage requirement: tenantId={} programId={} stage={} docTypeId={}",
                    actor.getTenantId(), req.programId, stage, req.documentTypeId);

            StageDocumentRequirement existing = persistence.findStageRequirement(actor, req.programId, stage, req.documentTypeId);
            if (existing != null) {
                logger.warn("Duplicate stage requirement rejected: tenantId={} programId={} stage={} docTypeId={}",
                        actor.getTenantId(), req.programId, stage, req.documentTypeId);
                throw new DocumentException(409, "DUPLICATE_STAGE_REQUIREMENT",
                        "A requirement for document type '" + docType.code + "' already exists for stage " + stage
                                + (req.programId != null ? " and program " + req.programId : " across the institution"));
            }

            Instant now = Instant.now();
            UUID reqId = UUID.randomUUID();
            boolean isMandatory = req.isMandatory == null || req.isMandatory;
            boolean isActive = req.isActive == null || req.isActive;

            StageDocumentRequirement entity = new StageDocumentRequirement(
                    reqId,
                    actor.getTenantId(),
                    req.programId,
                    null,
                    null,
                    stage,
                    req.documentTypeId,
                    docType.code,
                    docType.name,
                    isMandatory,
                    minCount,
                    maxCount,
                    req.submissionDeadlineDays,
                    req.description,
                    isActive,
                    now,
                    now,
                    actor.getUserId(),
                    null,
                    1
            );

            persistence.saveStageRequirement(actor, entity);
            logger.info("Successfully defined stage document requirement: id={} stage={} docType='{}' mandatory={}",
                    reqId, stage, docType.code, isMandatory);

            AuditEvent audit = AuditEvent.builder()
                    .action("document_requirement.defined")
                    .tenantId(actor.getTenantId().toString())
                    .principalId(actor.getUserId() != null ? actor.getUserId().toString() : null)
                    .principalRole(actor.getRole())
                    .resourceType("STAGE_DOCUMENT_REQUIREMENT")
                    .resourceId(reqId.toString())
                    .correlationId(actor.getCorrelationId())
                    .status("SUCCESS")
                    .severity("INFO")
                    .description("Defined document requirement: stage=" + stage + " docType=" + docType.code + " mandatory=" + isMandatory)
                    .build();
            logger.audit(audit);

            intelligenceService.publishStageRequirementDefined(actor, entity);
            return entity;
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            LogContext.clear();
        }
    }

    /**
     * Lists stage document requirements for the institution with optional stage, program, and active filters.
     */
    public List<StageDocumentRequirement> listStageRequirements(Actor actor, UUID programId, String stage, Boolean activeOnly) {
        requireCaller(actor);
        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        try {
            String normalizedStage = stage == null || stage.trim().isEmpty() ? null : stage.trim().toUpperCase();
            return persistence.listStageRequirements(actor, programId, normalizedStage, activeOnly);
        } finally {
            LogContext.clear();
        }
    }

    /**
     * Retrieves a single stage document requirement by ID.
     */
    public StageDocumentRequirement getStageRequirement(Actor actor, UUID id) {
        requireCaller(actor);
        if (id == null) {
            throw new DocumentException(422, "REQUIREMENT_ID_REQUIRED", "Stage requirement ID is required");
        }
        StageDocumentRequirement req = persistence.findStageRequirementById(actor, id);
        if (req == null) {
            throw new DocumentException(404, "REQUIREMENT_NOT_FOUND", "Stage document requirement not found");
        }
        return req;
    }

    /**
     * Updates an existing stage document requirement.
     */
    public StageDocumentRequirement updateStageRequirement(Actor actor, UUID id, UpdateStageRequirementRequest req) {
        requireCaller(actor);
        requireAdmin(actor);

        if (id == null) {
            throw new DocumentException(422, "REQUIREMENT_ID_REQUIRED", "Stage requirement ID is required");
        }
        if (req == null) {
            throw new DocumentException(422, "PAYLOAD_REQUIRED", "Update payload is required");
        }

        StageDocumentRequirement existing = persistence.findStageRequirementById(actor, id);
        if (existing == null) {
            throw new DocumentException(404, "REQUIREMENT_NOT_FOUND", "Stage document requirement not found");
        }

        boolean isMandatory = req.isMandatory != null ? req.isMandatory : existing.isMandatory;
        int minCount = req.minCount != null ? req.minCount : existing.minCount;
        if (minCount < 0) {
            throw new DocumentException(422, "INVALID_MIN_COUNT", "Minimum count cannot be negative");
        }
        Integer maxCount = req.maxCount != null ? req.maxCount : existing.maxCount;
        if (maxCount != null && maxCount < minCount) {
            throw new DocumentException(422, "INVALID_MAX_COUNT", "Maximum count cannot be less than minimum count");
        }
        Integer deadline = req.submissionDeadlineDays != null ? req.submissionDeadlineDays : existing.submissionDeadlineDays;
        String desc = req.description != null ? req.description : existing.description;
        boolean active = req.isActive != null ? req.isActive : existing.isActive;

        StageDocumentRequirement updated = new StageDocumentRequirement(
                existing.id,
                existing.tenantId,
                existing.programId,
                existing.programCode,
                existing.programName,
                existing.academicStage,
                existing.documentTypeId,
                existing.documentTypeCode,
                existing.documentTypeName,
                isMandatory,
                minCount,
                maxCount,
                deadline,
                desc,
                active,
                existing.createdAt,
                Instant.now(),
                existing.createdBy,
                actor.getUserId(),
                existing.rowVersion + 1
        );

        persistence.updateStageRequirement(actor, updated);

        AuditEvent audit = AuditEvent.builder()
                .action("document_requirement.updated")
                .tenantId(actor.getTenantId().toString())
                .principalId(actor.getUserId() != null ? actor.getUserId().toString() : null)
                .principalRole(actor.getRole())
                .resourceType("STAGE_DOCUMENT_REQUIREMENT")
                .resourceId(id.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Updated stage requirement id=" + id)
                .build();
        logger.audit(audit);

        intelligenceService.publishStageRequirementDefined(actor, updated);
        return updated;
    }

    /**
     * Soft-deletes a stage document requirement.
     */
    public void deleteStageRequirement(Actor actor, UUID id) {
        requireCaller(actor);
        requireAdmin(actor);

        if (id == null) {
            throw new DocumentException(422, "REQUIREMENT_ID_REQUIRED", "Stage requirement ID is required");
        }

        StageDocumentRequirement existing = persistence.findStageRequirementById(actor, id);
        if (existing == null) {
            throw new DocumentException(404, "REQUIREMENT_NOT_FOUND", "Stage document requirement not found");
        }

        persistence.deleteStageRequirement(actor, id);

        AuditEvent audit = AuditEvent.builder()
                .action("document_requirement.deleted")
                .tenantId(actor.getTenantId().toString())
                .principalId(actor.getUserId() != null ? actor.getUserId().toString() : null)
                .principalRole(actor.getRole())
                .resourceType("STAGE_DOCUMENT_REQUIREMENT")
                .resourceId(id.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Deleted stage requirement id=" + id)
                .build();
        logger.audit(audit);
    }

    /**
     * STM-06-US-003: Student uploads documents against stage requirements.
     * Accessible by Student for own profile, or College Admin / Registrar on behalf of student.
     */
    public StudentDocument uploadStudentDocument(Actor actor, UploadStudentDocumentRequest req) {
        requireCaller(actor);
        if (req == null) {
            throw new DocumentException(422, "PAYLOAD_REQUIRED", "Document upload payload is required");
        }

        UUID targetStudentId;
        if (actor.isStudent()) {
            targetStudentId = actor.getUserId();
        } else if (actor.isCollegeAdmin() || actor.isRegistrar()) {
            targetStudentId = req.studentId != null ? req.studentId : actor.getUserId();
        } else {
            throw new DocumentException(403, "FORBIDDEN", "Only students or authorized administrators may upload documents");
        }

        if (req.documentTypeId == null) {
            throw new DocumentException(422, "DOCUMENT_TYPE_REQUIRED", "Document type ID is required");
        }
        DocumentType dt = persistence.findDocumentTypeById(actor, req.documentTypeId);
        if (dt == null || !dt.isActive) {
            throw new DocumentException(404, "DOCUMENT_TYPE_NOT_FOUND", "Active document type not found for ID: " + req.documentTypeId);
        }

        if (req.stageRequirementId != null) {
            StageDocumentRequirement sdr = persistence.findStageRequirementById(actor, req.stageRequirementId);
            if (sdr == null || !sdr.isActive) {
                throw new DocumentException(404, "STAGE_REQUIREMENT_NOT_FOUND", "Active stage requirement not found for ID: " + req.stageRequirementId);
            }
            if (!sdr.documentTypeId.equals(req.documentTypeId)) {
                throw new DocumentException(422, "REQUIREMENT_TYPE_MISMATCH", "Selected document type does not match the stage requirement");
            }
        }

        if (req.title == null || req.title.trim().length() < 2 || req.title.trim().length() > 200) {
            throw new DocumentException(422, "INVALID_TITLE", "Document title must be between 2 and 200 characters");
        }

        String mimeType = validateSecureUpload(req.mimeType, req.sizeBytes, req.fileName);
        String fileName = sanitizeFileName(req.fileName, mimeType);
        byte[] contentBytes = decodeAndValidateContent(req, mimeType);
        String checksum = req.checksumSha256 != null && !req.checksumSha256.trim().isEmpty()
                ? normalizeChecksum(req.checksumSha256.trim()) : null;
        if (contentBytes != null) {
            String computed = sha256Hex(contentBytes);
            if (checksum == null) {
                checksum = computed;
            } else if (!checksum.equalsIgnoreCase(computed)) {
                throw new DocumentException(422, "CHECKSUM_MISMATCH",
                        "Declared checksumSha256 does not match decoded content");
            }
        }

        UUID docId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID linkId = UUID.randomUUID();
        Instant now = Instant.now();

        String storageBucket = objectStorage.getDefaultBucket();
        String storagePath = "tenants/" + actor.getTenantId() + "/students/" + targetStudentId + "/" + docId + "/v1-" + fileName;
        if (checksum == null || checksum.isEmpty()) {
            checksum = "sha256:simulated-" + docId;
        }

        // 1) Store bytes first (trusted server-side path) when present
        if (contentBytes != null) {
            try {
                objectStorage.putObject(storageBucket, storagePath, contentBytes, mimeType);
            } catch (DocumentStorageException e) {
                throw new DocumentException(503, e.getCode(), "Object storage put failed: " + e.getMessage());
            }
        }

        UUID targetCollegeId = req.collegeId != null ? req.collegeId : UUID.fromString("a0000000-0000-0000-0000-000000000002");

        StudentDocument doc = new StudentDocument(
                docId,
                actor.getTenantId(),
                targetCollegeId,
                req.documentTypeId,
                dt.code,
                dt.name,
                req.title.trim(),
                dt.defaultClassification,
                "SUBMITTED",
                targetStudentId,
                storageBucket,
                storagePath,
                mimeType,
                req.sizeBytes,
                checksum,
                1,
                now,
                now,
                actor.getUserId(),
                actor.getUserId(),
                1,
                null,
                null,
                null,
                req.expiresAt,
                dt.retentionPolicyCode != null ? dt.retentionPolicyCode : "RET_PERMANENT"
        );

        DocumentVersion version = new DocumentVersion(
                versionId,
                actor.getTenantId(),
                docId,
                1,
                storagePath,
                req.sizeBytes,
                checksum,
                req.changeNote != null ? req.changeNote.trim() : "Initial stage submission",
                now,
                actor.getUserId()
        );

        DocumentLink link = new DocumentLink(
                linkId,
                actor.getTenantId(),
                docId,
                "STUDENT",
                targetStudentId,
                "STAGE_REQUIREMENT_SUBMISSION",
                now,
                actor.getUserId()
        );

        // 2) Register document as pending scan
        persistence.saveStudentDocument(actor, doc, version, link);
        recordScanState(actor, docId, SCAN_PENDING, "document.malware_scan_pending");

        // 3–5) Scan actual content through server-side adapter; record tenant-scoped result
        String finalScan = executeMalwareScanLifecycle(actor, docId, fileName, mimeType, checksum,
                req.sizeBytes, contentBytes);
        if (SCAN_INFECTED.equals(finalScan)) {
            throw new DocumentException(422, "MALWARE_DETECTED",
                    "Upload quarantined by malware scan; document retained as INFECTED");
        }
        if (SCAN_FAILED.equals(finalScan)) {
            throw new DocumentException(503, "SCAN_FAILED",
                    "Malware scan failed or scanner unavailable; document is not eligible for use");
        }

        AuditEvent audit = AuditEvent.builder()
                .action("document.uploaded")
                .tenantId(actor.getTenantId().toString())
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(docId.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Student document uploaded: docId=" + docId + ", docType=" + dt.code
                        + ", owner=" + targetStudentId + ", malwareScan=" + finalScan)
                .build();
        logger.audit(audit);

        intelligenceService.publishDocumentUploaded(actor, doc, version);
        return doc;
    }

    public List<StudentDocument> listStudentDocuments(Actor actor, UUID studentId, String status) {
        requireCaller(actor);
        UUID targetStudentId;
        if (actor.isStudent()) {
            if (studentId != null && !studentId.equals(actor.getUserId())) {
                throw new DocumentException(403, "FORBIDDEN", "Students cannot view other students' documents");
            }
            targetStudentId = actor.getUserId();
        } else if (actor.isCollegeAdmin() || actor.isRegistrar()) {
            targetStudentId = studentId != null ? studentId : actor.getUserId();
        } else {
            throw new DocumentException(403, "FORBIDDEN", "Unauthorized access to student documents");
        }

        return persistence.listStudentDocuments(actor, targetStudentId, status);
    }

    public List<StudentChecklistItem> getStudentChecklist(Actor actor, UUID studentId, String stage, UUID programId) {
        requireCaller(actor);
        UUID targetStudentId = actor.isStudent() ? actor.getUserId() : (studentId != null ? studentId : actor.getUserId());
        List<StageDocumentRequirement> requirements = persistence.listStageRequirements(actor, programId, stage, true);
        List<StudentDocument> uploadedDocs = persistence.listStudentDocuments(actor, targetStudentId, null);

        List<StudentChecklistItem> checklist = new java.util.ArrayList<StudentChecklistItem>();
        for (StageDocumentRequirement req : requirements) {
            List<StudentDocument> matching = new java.util.ArrayList<StudentDocument>();
            boolean hasApproved = false;
            boolean hasSubmitted = false;
            boolean hasRejected = false;
            for (StudentDocument doc : uploadedDocs) {
                if (doc.documentTypeId.equals(req.documentTypeId)) {
                    matching.add(doc);
                    if ("APPROVED".equalsIgnoreCase(doc.status)) {
                        hasApproved = true;
                    } else if ("SUBMITTED".equalsIgnoreCase(doc.status)) {
                        hasSubmitted = true;
                    } else if ("REJECTED".equalsIgnoreCase(doc.status)) {
                        hasRejected = true;
                    }
                }
            }
            String status = "PENDING";
            if (hasApproved) {
                status = "VERIFIED";
            } else if (hasSubmitted) {
                status = "SUBMITTED";
            } else if (hasRejected) {
                status = "REJECTED";
            }
            checklist.add(new StudentChecklistItem(req, matching, status));
        }
        return checklist;
    }

    /**
     * STM-06-US-004: Institutional officer retrieves the verification queue of submitted documents.
     */
    public List<VerificationQueueItem> getVerificationQueue(Actor actor, String statusFilter) {
        requireCaller(actor);
        requireRegistrarCampus(actor);

        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        try {
            return persistence.getVerificationQueue(actor, statusFilter);
        } finally {
            LogContext.clear();
        }
    }

    /**
     * STM-06-US-015: Lists documents expiring within the given window for the registrar's campus (uses doc.expires_at).
     */
    public List<StudentDocument> listExpiringDocuments(Actor actor, int withinDays) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        if (withinDays < 1) {
            throw new DocumentException(422, "INVALID_WINDOW", "withinDays must be at least 1");
        }
        Instant now = Instant.now();
        Instant windowEnd = now.plus(withinDays, ChronoUnit.DAYS);
        List<StudentDocument> expiring = persistence.listExpiringDocuments(actor, actor.getCollegeId(), now, windowEnd);
        ensureExpiryNotifications(actor, expiring);
        return expiring;
    }

    /**
     * STM-06-US-015: In-app expiry notifications for the calling registrar (PostgreSQL).
     */
    public List<DocumentExpiryNotification> listInAppNotifications(Actor actor) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        syncExpiryNotifications(actor, DEFAULT_EXPIRY_WINDOW_DAYS);
        return persistence.listExpiryNotifications(actor);
    }

    /**
     * STM-06-US-015: Marks an in-app expiry notification as read for the calling registrar.
     */
    public DocumentExpiryNotification markNotificationRead(Actor actor, UUID notificationId) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        if (notificationId == null) {
            throw new DocumentException(422, "NOTIFICATION_ID_REQUIRED", "notificationId is required");
        }
        DocumentExpiryNotification existing = persistence.findExpiryNotificationById(actor, notificationId);
        if (existing == null) {
            throw new DocumentException(404, "NOTIFICATION_NOT_FOUND", "Notification not found");
        }
        DocumentExpiryNotification marked = persistence.markExpiryNotificationRead(actor, notificationId);
        if (marked == null) {
            throw new DocumentException(404, "NOTIFICATION_NOT_FOUND", "Notification not found");
        }
        return marked;
    }

    /**
     * STM-06-US-015: Registrar sets document expiry (persists to doc.expires_at when available).
     */
    public StudentDocument setDocumentExpiry(Actor actor, UUID documentId, Instant expiresAt) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        if (documentId == null) {
            throw new DocumentException(422, "DOCUMENT_ID_REQUIRED", "Document ID is required");
        }
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        requireCampusMatch(actor, doc.collegeId);
        persistence.updateStudentDocumentExpiresAt(actor, documentId, expiresAt);
        return persistence.findStudentDocumentById(actor, documentId);
    }

    /**
     * STM-06-US-006: Registrar corrects document metadata (audited; never on APPROVED documents).
     */
    public StudentDocument updateDocumentMetadata(Actor actor, UUID documentId, UpdateDocumentMetadataRequest req) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        if (documentId == null) {
            throw new DocumentException(422, "DOCUMENT_ID_REQUIRED", "Document ID is required");
        }
        if (req == null) {
            throw new DocumentException(422, "PAYLOAD_REQUIRED", "Metadata correction payload is required");
        }
        String correctionNote = req.correctionNote == null ? "" : req.correctionNote.trim();
        if (correctionNote.length() < 3) {
            throw new DocumentException(422, "CORRECTION_NOTE_REQUIRED",
                    "Correction note (minimum 3 characters) is required for audit");
        }

        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        requireCampusMatch(actor, doc.collegeId);

        if ("APPROVED".equalsIgnoreCase(doc.status)) {
            throw new DocumentException(409, "DOCUMENT_ALREADY_VERIFIED",
                    "Cannot correct metadata on a document that has already been verified and approved");
        }

        boolean anyChange = false;
        String newTitle = doc.title;
        if (req.title != null) {
            String trimmed = req.title.trim();
            if (trimmed.isEmpty()) {
                throw new DocumentException(422, "DOCUMENT_TITLE_REQUIRED", "Document title cannot be blank");
            }
            if (!trimmed.equals(doc.title)) {
                anyChange = true;
            }
            newTitle = trimmed;
        }

        String newClassification = doc.classification;
        if (req.classification != null) {
            String normalized = req.classification.trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_CLASSIFICATIONS.contains(normalized)) {
                throw new DocumentException(422, "INVALID_CLASSIFICATION",
                        "Classification must be one of: PUBLIC, INTERNAL, CONFIDENTIAL, RESTRICTED");
            }
            if (!normalized.equals(doc.classification)) {
                anyChange = true;
            }
            newClassification = normalized;
        }

        Instant newExpiresAt = doc.expiresAt;
        if (req.expiresAtSpecified) {
            if (!Objects.equals(req.expiresAt, doc.expiresAt)) {
                anyChange = true;
            }
            newExpiresAt = req.expiresAt;
        }

        UUID newDocumentTypeId = doc.documentTypeId;
        String newDocumentTypeCode = doc.documentTypeCode;
        String newDocumentTypeName = doc.documentTypeName;
        if (req.documentTypeId != null) {
            if (!req.documentTypeId.equals(doc.documentTypeId)) {
                DocumentType docType = persistence.findDocumentTypeById(actor, req.documentTypeId);
                if (docType == null) {
                    throw new DocumentException(404, "DOCUMENT_TYPE_NOT_FOUND",
                            "Document type not found: " + req.documentTypeId);
                }
                anyChange = true;
                newDocumentTypeId = docType.id;
                newDocumentTypeCode = docType.code;
                newDocumentTypeName = docType.name;
            }
        }

        if (!anyChange) {
            throw new DocumentException(422, "NO_METADATA_CHANGES",
                    "At least one metadata field must change");
        }

        persistence.updateStudentDocumentMetadata(actor, documentId, newTitle, newClassification,
                newExpiresAt, newDocumentTypeId, newDocumentTypeCode, newDocumentTypeName);

        StudentDocument updated = persistence.findStudentDocumentById(actor, documentId);

        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.metadata_corrected")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(doc.id.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Registrar metadata correction: " + correctionNote)
                .build();
        logger.audit(audit);

        intelligenceService.publishDocumentMetadataUpdated(actor, doc, updated, correctionNote);
        return updated;
    }

    private void syncExpiryNotifications(Actor actor, int withinDays) {
        Instant now = Instant.now();
        Instant windowEnd = now.plus(withinDays, ChronoUnit.DAYS);
        List<StudentDocument> expiring = persistence.listExpiringDocuments(actor, actor.getCollegeId(), now, windowEnd);
        ensureExpiryNotifications(actor, expiring);
    }

    private void ensureExpiryNotifications(Actor actor, List<StudentDocument> expiring) {
        if (expiring == null || expiring.isEmpty()) {
            return;
        }
        UUID tenantId = actor.getTenantId();
        UUID userId = actor.getUserId();
        Instant now = Instant.now();
        for (StudentDocument doc : expiring) {
            persistence.upsertExpiryNotification(actor, new DocumentExpiryNotification(
                    UUID.randomUUID(),
                    tenantId,
                    userId,
                    NOTIFICATION_DOCUMENT_EXPIRING,
                    doc.id,
                    doc.expiresAt,
                    false,
                    now));
        }
    }

    /**
     * STM-06-US-004: Institutional officer verifies and approves or rejects a student document.
     * A/R requires active IAM delegation (D12a). Same actor cannot verify then approve without resubmit (D10).
     */
    public DocumentVerificationRecord verifyDocument(Actor actor, UUID documentId, VerificationDecisionRequest req) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        requireDelegationForApproveReject(actor);

        if (documentId == null) {
            throw new DocumentException(422, "DOCUMENT_ID_REQUIRED", "Document ID is required for verification");
        }
        if (req == null || req.decision == null || req.decision.trim().isEmpty()) {
            throw new DocumentException(422, "DECISION_REQUIRED", "Verification decision (APPROVE or REJECT) is required");
        }

        String rawDecision = req.decision.trim().toUpperCase();
        if (!"APPROVE".equals(rawDecision) && !"REJECT".equals(rawDecision)) {
            throw new DocumentException(422, "INVALID_DECISION", "Decision must be either 'APPROVE' or 'REJECT'");
        }

        String notes = req.rejectionReason != null && !req.rejectionReason.trim().isEmpty()
                ? req.rejectionReason.trim()
                : (req.verificationNotes != null ? req.verificationNotes.trim() : "");

        if ("REJECT".equals(rawDecision) && (notes.isEmpty() || notes.length() < 3)) {
            throw new DocumentException(422, "REJECTION_REASON_REQUIRED", "Rejection reason (minimum 3 characters) is required when rejecting a document");
        }

        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        requireCampusMatch(actor, doc.collegeId);
        // Fail-closed: Registrar cannot approve/reject until malware scan is CLEAN
        requireScanClean(actor, documentId);

        if ("APPROVE".equals(rawDecision)) {
            DocumentVerificationRecord priorByActor = persistence.findLatestVerificationByDocumentId(actor, documentId);
            // If this actor already acted as verifier/decider on this document and it was not
            // resubmitted afterward, deny approve (same actor cannot verify and approve).
            if (priorByActor != null && actor.getUserId().equals(priorByActor.createdBy)) {
                Instant docTouch = doc.updatedAt != null ? doc.updatedAt : doc.createdAt;
                if (priorByActor.verifiedAt != null && docTouch != null && !docTouch.isAfter(priorByActor.verifiedAt)) {
                    throw new DocumentException(403, "SAME_ACTOR_VERIFY_APPROVE",
                            "The same actor cannot both verify and approve in one workflow");
                }
            }
        }

        String newStatus;
        String verificationResult;
        String defaultPrefix;
        if ("APPROVE".equals(rawDecision)) {
            newStatus = "APPROVED";
            verificationResult = "VALID";
            defaultPrefix = "VERIFIED-";
        } else {
            newStatus = "REJECTED";
            verificationResult = "INVALID";
            defaultPrefix = "REJECTED-";
        }

        String code = req.verificationCode != null && !req.verificationCode.trim().isEmpty()
                ? req.verificationCode.trim()
                : defaultPrefix + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        UUID verificationId = UUID.randomUUID();
        Instant now = Instant.now();

        DocumentVerificationRecord verification = new DocumentVerificationRecord(
                verificationId,
                actor.getTenantId(),
                doc.id,
                "STUDENT",
                doc.ownerId,
                code,
                verificationResult,
                notes,
                now,
                now,
                actor.getUserId()
        );

        FlowTracker tracker = logger.flow("verify-student-document", actor.getCorrelationId());
        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        LogContext.setUserRole(actor.getRole());

        try {
            persistence.recordVerificationDecision(actor, doc.id, newStatus, verification);

            logger.info("Recorded document verification: docId={} decision={} status={} result={}",
                    doc.id, rawDecision, newStatus, verificationResult);

            AuditEvent audit = AuditEvent.builder()
                    .action("document.verified")
                    .tenantId(actor.getTenantId().toString())
                    .principalId(actor.getUserId().toString())
                    .principalRole(actor.getRole())
                    .resourceType("STUDENT_DOCUMENT")
                    .resourceId(doc.id.toString())
                    .correlationId(actor.getCorrelationId())
                    .status("SUCCESS")
                    .severity("INFO")
                    .description("Document verification decision=" + rawDecision + ", status=" + newStatus + (notes.isEmpty() ? "" : ", reason=" + notes))
                    .build();
            logger.audit(audit);

            intelligenceService.publishDocumentVerified(actor, doc, verification, rawDecision, newStatus);
            return verification;
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            LogContext.clear();
        }
    }

    /**
     * STM-06-US-005: Student resubmits a rejected document with an updated file version.
     * Enforces ownership/role, rejected status, mime-type/size/checksum/note validation,
     * increments version_no, resets status to SUBMITTED, and emits student.document.uploaded.v1.
     */
    public StudentDocument resubmitStudentDocument(Actor actor, UUID documentId, ResubmitDocumentRequest req) {
        requireCaller(actor);
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required for resubmission");
        }
        if (req == null) {
            throw new DocumentException(422, "MISSING_PAYLOAD", "Resubmission payload is required");
        }

        StudentDocument existing = persistence.findStudentDocumentById(actor, documentId);
        if (existing == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found in caller tenant: " + documentId);
        }

        // Ownership or Admin authorization check
        boolean isOwner = actor.getUserId() != null && actor.getUserId().equals(existing.ownerId);
        boolean isAdmin = actor.isCollegeAdmin() || actor.isRegistrar();
        if (!isOwner && !isAdmin) {
            logger.warn("Security violation: Caller {} is not owner of doc {}", actor.getUserId(), documentId);
            throw new DocumentException(403, "FORBIDDEN", "Only the document owner or an authorized administrator can resubmit this document");
        }

        // Status guardrails: cannot resubmit if already APPROVED
        if ("APPROVED".equalsIgnoreCase(existing.status)) {
            throw new DocumentException(409, "DOCUMENT_ALREADY_APPROVED", "Cannot resubmit a document that has already been verified and approved");
        }

        // File validation + malware scan (STM-06-EN-003)
        String secureMime = validateSecureUpload(req.mimeType, req.sizeBytes, req.fileName);
        req.mimeType = secureMime;
        String resubmitName = sanitizeFileName(req.fileName, secureMime);
        req.fileName = resubmitName;

        UploadStudentDocumentRequest contentProbe = new UploadStudentDocumentRequest();
        contentProbe.contentBase64 = req.contentBase64;
        contentProbe.sizeBytes = req.sizeBytes;
        byte[] contentBytes = decodeAndValidateContent(contentProbe, secureMime);
        if (contentBytes != null) {
            String computed = sha256Hex(contentBytes);
            if (req.checksumSha256 == null || req.checksumSha256.trim().isEmpty()) {
                req.checksumSha256 = computed;
            } else if (!normalizeChecksum(req.checksumSha256).equals(computed)) {
                throw new DocumentException(422, "CHECKSUM_MISMATCH",
                        "Declared checksumSha256 does not match decoded content");
            }
        }

        if (req.checksumSha256 == null || req.checksumSha256.trim().isEmpty()) {
            throw new DocumentException(422, "MISSING_CHECKSUM", "File SHA-256 checksum is required");
        }
        if (req.changeNote == null || req.changeNote.trim().length() < 3) {
            throw new DocumentException(422, "INVALID_CHANGE_NOTE", "Change note explaining resubmission must be at least 3 characters");
        }

        int nextVersion = existing.currentVersionNo + 1;
        // Always construct server-side path (ignore client storagePath for Storage-backed bytes)
        String storageBucket = objectStorage.getDefaultBucket();
        String storagePath = "tenants/" + actor.getTenantId() + "/students/" + existing.ownerId
                + "/" + existing.id + "/v" + nextVersion + "-" + resubmitName;

        if (contentBytes != null) {
            try {
                objectStorage.putObject(storageBucket, storagePath, contentBytes, secureMime);
            } catch (DocumentStorageException e) {
                throw new DocumentException(503, e.getCode(), "Object storage put failed: " + e.getMessage());
            }
        }

        DocumentVersion newVersion = new DocumentVersion(
                UUID.randomUUID(),
                actor.getTenantId(),
                existing.id,
                nextVersion,
                storagePath.trim(),
                req.sizeBytes,
                req.checksumSha256.trim(),
                req.changeNote.trim(),
                Instant.now(),
                actor.getUserId()
        );

        FlowTracker tracker = logger.flow("resubmit-student-document", actor.getCorrelationId());
        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        LogContext.setUserRole(actor.getRole());

        try {
            persistence.resubmitStudentDocument(actor, existing.id, newVersion, req.mimeType.trim());
            recordScanState(actor, existing.id, SCAN_PENDING, "document.malware_scan_pending");
            String rescanStatus = executeMalwareScanLifecycle(actor, existing.id, resubmitName, secureMime,
                    req.checksumSha256.trim(), req.sizeBytes, contentBytes);
            if (SCAN_INFECTED.equals(rescanStatus)) {
                throw new DocumentException(422, "MALWARE_DETECTED",
                        "Resubmission quarantined by malware scan; document retained as INFECTED");
            }
            if (SCAN_FAILED.equals(rescanStatus)) {
                throw new DocumentException(503, "SCAN_FAILED",
                        "Malware scan failed or scanner unavailable; document is not eligible for use");
            }

            StudentDocument updated = persistence.findStudentDocumentById(actor, existing.id);
            logger.info("Resubmitted student document: docId={} version={} status=SUBMITTED",
                    existing.id, nextVersion);

            AuditEvent audit = AuditEvent.builder()
                    .action("document.resubmitted")
                    .tenantId(actor.getTenantId().toString())
                    .principalId(actor.getUserId().toString())
                    .principalRole(actor.getRole())
                    .resourceType("STUDENT_DOCUMENT")
                    .resourceId(existing.id.toString())
                    .correlationId(actor.getCorrelationId())
                    .status("SUCCESS")
                    .severity("INFO")
                    .description("Student resubmitted document version v" + nextVersion + ": note=" + req.changeNote.trim())
                    .build();
            logger.audit(audit);

            intelligenceService.publishDocumentUploaded(actor, updated, newVersion);
            return updated;
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            LogContext.clear();
        }
    }

    /**
     * STM-06-US-010: Student requests re-verification without uploading a new file version.
     * Allowed when status is REJECTED or APPROVED; returns document to the verification queue (SUBMITTED).
     */
    public StudentDocument requestReverification(Actor actor, UUID documentId, String reason) {
        requireCaller(actor);
        if (!actor.isStudent()) {
            logger.warn("Re-verification request denied for non-student role={}", actor.getRole());
            throw new DocumentException(403, "FORBIDDEN", "Only the document owner student may request re-verification");
        }
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required for re-verification request");
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new DocumentException(422, "MISSING_REASON", "Reason for re-verification is required");
        }
        String trimmedReason = reason.trim();
        if (trimmedReason.length() < 3) {
            throw new DocumentException(422, "INVALID_REASON", "Re-verification reason must be at least 3 characters");
        }

        StudentDocument existing = persistence.findStudentDocumentById(actor, documentId);
        if (existing == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found in caller tenant: " + documentId);
        }
        if (!actor.getUserId().equals(existing.ownerId)) {
            logger.warn("Security violation: Student {} attempted re-verification on doc {} owned by {}",
                    actor.getUserId(), documentId, existing.ownerId);
            throw new DocumentException(403, "FORBIDDEN", "Students may only request re-verification for their own documents");
        }

        String status = existing.status == null ? "" : existing.status.toUpperCase(Locale.ROOT);
        if ("SUBMITTED".equals(status)) {
            throw new DocumentException(409, "ALREADY_AWAITING_REVIEW",
                    "Document is already submitted and awaiting verification");
        }
        if (!"REJECTED".equals(status) && !"APPROVED".equals(status)) {
            throw new DocumentException(409, "INVALID_STATUS_FOR_REVERIFICATION",
                    "Re-verification may only be requested for rejected or approved documents");
        }

        FlowTracker tracker = logger.flow("request-document-reverification", actor.getCorrelationId());
        LogContext.setTenantId(actor.getTenantId().toString());
        LogContext.setUserId(actor.getUserId().toString());
        LogContext.setUserRole(actor.getRole());

        try {
            persistence.requestDocumentReverification(actor, existing.id);

            StudentDocument updated = persistence.findStudentDocumentById(actor, existing.id);
            logger.info("Re-verification requested: docId={} priorStatus={} newStatus=SUBMITTED",
                    existing.id, existing.status);

            AuditEvent audit = AuditEvent.builder()
                    .action("document.reverification_requested")
                    .tenantId(actor.getTenantId().toString())
                    .principalId(actor.getUserId().toString())
                    .principalRole(actor.getRole())
                    .resourceType("STUDENT_DOCUMENT")
                    .resourceId(existing.id.toString())
                    .correlationId(actor.getCorrelationId())
                    .status("SUCCESS")
                    .severity("INFO")
                    .description("Student requested document re-verification: reason=" + trimmedReason)
                    .build();
            logger.audit(audit);

            intelligenceService.publishDocumentReverificationRequested(actor, updated, trimmedReason, existing.status);
            return updated;
        } finally {
            if (tracker != null) {
                tracker.close();
            }
            LogContext.clear();
        }
    }

    /**
     * STM-06-US-005: Retrieves the latest verification decision and feedback for a student document.
     */
    public DocumentVerificationRecord getLatestVerification(Actor actor, UUID documentId) {
        requireCaller(actor);
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required");
        }
        DocumentVerificationRecord record = persistence.findLatestVerificationByDocumentId(actor, documentId);
        if (record == null) {
            throw new DocumentException(404, "VERIFICATION_NOT_FOUND", "No verification record found for document: " + documentId);
        }
        return record;
    }

    /**
     * STM-06-US-006: Record regulatory access log when a document is viewed or downloaded.
     */
    public DocumentAccessLog recordAccessLog(Actor actor, UUID documentId, String channel, String clientIp) {
        requireCaller(actor);
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required");
        }
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        if (actor.isStudent() && !actor.getUserId().equals(doc.ownerId)) {
            throw new DocumentException(403, "FORBIDDEN", "Unauthorized access to document");
        }
        String safeChannel = (channel == null || channel.trim().isEmpty()) ? "DOWNLOAD" : channel.trim().toUpperCase();
        DocumentAccessLog log = persistence.recordAccessLog(actor, documentId, safeChannel, "DOWNLOADED", clientIp);

        // Audit & Intelligence
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.accessed")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(doc.id.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Document accessed via channel: " + safeChannel)
                .build();
        logger.audit(audit);

        intelligenceService.publishDocumentAccessed(actor, doc, safeChannel);
        return log;
    }

    /**
     * STM-06-US-006: Retrieves regulatory access audit trail for a document.
     */
    public List<DocumentAccessLog> getDocumentAuditTrail(Actor actor, UUID documentId) {
        requireCaller(actor);
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required");
        }
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        if (actor.isStudent() && !actor.getUserId().equals(doc.ownerId)) {
            throw new DocumentException(403, "FORBIDDEN", "Unauthorized access to document audit trail");
        }
        return persistence.listAccessLogs(actor, documentId);
    }

    /**
     * STM-06-US-006: Computes retention and expiration status for a student document.
     */
    public RetentionInfo computeRetentionInfo(StudentDocument doc) {
        String policy = doc.retentionPolicyCode != null ? doc.retentionPolicyCode : "RET_PERMANENT";
        Instant cutoff = null;
        Instant now = Instant.now();
        if ("RET_7_YEARS".equalsIgnoreCase(policy)) {
            cutoff = doc.createdAt.plus(7 * 365, ChronoUnit.DAYS);
        } else if ("RET_1_YEAR".equalsIgnoreCase(policy)) {
            cutoff = doc.createdAt.plus(365, ChronoUnit.DAYS);
        } else if ("RET_10_YEARS".equalsIgnoreCase(policy)) {
            cutoff = doc.createdAt.plus(10 * 365, ChronoUnit.DAYS);
        }
        boolean isExpired = doc.expiresAt != null && now.isAfter(doc.expiresAt);
        boolean isExpiringSoon = doc.expiresAt != null && !isExpired && now.plus(30, ChronoUnit.DAYS).isAfter(doc.expiresAt);
        return new RetentionInfo(policy, cutoff, isExpired, isExpiringSoon, doc.expiresAt);
    }

    /**
     * STM-06-US-006: Retrieves retention and expiration details for a document.
     */
    public RetentionInfo getRetentionInfo(Actor actor, UUID documentId) {
        requireCaller(actor);
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required");
        }
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        if (actor.isStudent() && !actor.getUserId().equals(doc.ownerId)) {
            throw new DocumentException(403, "FORBIDDEN", "Unauthorized access to document retention");
        }
        return computeRetentionInfo(doc);
    }

    // --- STM-06-US-012 document access permissions (append-only via doc.document_links) ---

    public static class GrantDocumentAccessRequest {
        public UUID granteeId;
        public String granteeType; // STAFF | EXTERNAL_AGENCY
        public String purpose;
    }

    public DocumentLink grantDocumentAccess(Actor actor, UUID documentId, GrantDocumentAccessRequest req) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required");
        }
        if (req == null || req.granteeId == null) {
            throw new DocumentException(422, "GRANTEE_REQUIRED", "granteeId is required");
        }
        String granteeType = req.granteeType == null ? "" : req.granteeType.trim().toUpperCase();
        if (!"STAFF".equals(granteeType) && !"EXTERNAL_AGENCY".equals(granteeType)) {
            throw new DocumentException(422, "INVALID_GRANTEE_TYPE", "granteeType must be STAFF or EXTERNAL_AGENCY");
        }
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        Instant now = Instant.now();
        DocumentLink link = new DocumentLink(UUID.randomUUID(), actor.getTenantId(), documentId, granteeType,
                req.granteeId, "ACCESS_GRANTED", now, actor.getUserId());
        persistence.saveDocumentLink(actor, link);
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.access_granted")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(documentId.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Access granted to " + granteeType + " " + req.granteeId
                        + (req.purpose != null ? (" purpose=" + req.purpose) : ""))
                .build();
        logger.audit(audit);
        return link;
    }

    public DocumentLink revokeDocumentAccess(Actor actor, UUID documentId, UUID granteeId, String granteeType) {
        requireCaller(actor);
        requireRegistrarCampus(actor);
        if (documentId == null || granteeId == null) {
            throw new DocumentException(422, "MISSING_FIELDS", "documentId and granteeId are required");
        }
        String type = granteeType == null ? "STAFF" : granteeType.trim().toUpperCase();
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        boolean hadActive = false;
        for (DocumentLink existing : persistence.listDocumentLinks(actor, documentId)) {
            if (type.equals(existing.entityType) && granteeId.equals(existing.entityId)) {
                if ("ACCESS_GRANTED".equals(existing.relation)) {
                    hadActive = true;
                    break;
                }
                if ("ACCESS_REVOKED".equals(existing.relation)) {
                    break;
                }
            }
        }
        if (!hadActive) {
            throw new DocumentException(404, "ACCESS_GRANT_NOT_FOUND", "No active access grant found for grantee");
        }
        Instant now = Instant.now();
        DocumentLink link = new DocumentLink(UUID.randomUUID(), actor.getTenantId(), documentId, type,
                granteeId, "ACCESS_REVOKED", now, actor.getUserId());
        persistence.saveDocumentLink(actor, link);
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.access_revoked")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(documentId.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Access revoked for " + type + " " + granteeId)
                .build();
        logger.audit(audit);
        return link;
    }

    public List<DocumentLink> listDocumentAccessGrants(Actor actor, UUID documentId) {
        requireCaller(actor);
        StudentDocument doc = requireDocumentReadable(actor, documentId);
        List<DocumentLink> all = persistence.listDocumentLinks(actor, documentId);
        List<DocumentLink> grants = new ArrayList<DocumentLink>();
        for (DocumentLink link : all) {
            if ("ACCESS_GRANTED".equals(link.relation) || "ACCESS_REVOKED".equals(link.relation)) {
                grants.add(link);
            }
        }
        return grants;
    }

    // --- STM-06-US-013 document-sharing consent ---

    public static class SharingConsentRequest {
        public String purpose;
    }

    public DocumentLink recordSharingConsent(Actor actor, UUID documentId, SharingConsentRequest req) {
        requireCaller(actor);
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required");
        }
        if (req == null || req.purpose == null || req.purpose.trim().isEmpty()) {
            throw new DocumentException(422, "PURPOSE_REQUIRED", "Sharing purpose is required");
        }
        String purpose = req.purpose.trim().toUpperCase().replace(' ', '_');
        if (purpose.length() > 64) {
            purpose = purpose.substring(0, 64);
        }
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        boolean ownerOrAdmin = (actor.isStudent() && actor.getUserId().equals(doc.ownerId))
                || actor.isCollegeAdmin() || actor.isRegistrar();
        if (!ownerOrAdmin) {
            throw new DocumentException(403, "FORBIDDEN", "Only document owner or registrar may record sharing consent");
        }
        Instant now = Instant.now();
        DocumentLink link = new DocumentLink(UUID.randomUUID(), actor.getTenantId(), documentId,
                "PURPOSE:" + purpose, actor.getUserId(), "SHARE_CONSENT", now, actor.getUserId());
        persistence.saveDocumentLink(actor, link);
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.sharing_consent_recorded")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(documentId.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Sharing consent recorded purpose=" + purpose)
                .build();
        logger.audit(audit);
        return link;
    }

    public DocumentLink withdrawSharingConsent(Actor actor, UUID documentId, String purpose) {
        requireCaller(actor);
        if (documentId == null || purpose == null || purpose.trim().isEmpty()) {
            throw new DocumentException(422, "MISSING_FIELDS", "documentId and purpose are required");
        }
        String normalized = purpose.trim().toUpperCase().replace(' ', '_');
        if (normalized.length() > 64) {
            normalized = normalized.substring(0, 64);
        }
        String entityType = "PURPOSE:" + normalized;
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        boolean ownerOrAdmin = (actor.isStudent() && actor.getUserId().equals(doc.ownerId))
                || actor.isCollegeAdmin() || actor.isRegistrar();
        if (!ownerOrAdmin) {
            throw new DocumentException(403, "FORBIDDEN", "Only document owner or registrar may withdraw sharing consent");
        }
        boolean hadActive = false;
        for (DocumentLink existing : persistence.listDocumentLinks(actor, documentId)) {
            if (entityType.equals(existing.entityType) && actor.getUserId().equals(existing.entityId)) {
                if ("SHARE_CONSENT".equals(existing.relation)) {
                    hadActive = true;
                    break;
                }
                if ("SHARE_CONSENT_WITHDRAWN".equals(existing.relation)) {
                    break;
                }
            }
        }
        // Also allow withdraw of any active consent for purpose when registrar acts
        if (!hadActive && (actor.isCollegeAdmin() || actor.isRegistrar())) {
            for (DocumentLink existing : persistence.listDocumentLinks(actor, documentId)) {
                if (entityType.equals(existing.entityType) && "SHARE_CONSENT".equals(existing.relation)) {
                    hadActive = true;
                    break;
                }
            }
        }
        if (!hadActive) {
            throw new DocumentException(404, "CONSENT_NOT_FOUND", "No active sharing consent found for purpose");
        }
        Instant now = Instant.now();
        DocumentLink link = new DocumentLink(UUID.randomUUID(), actor.getTenantId(), documentId,
                entityType, actor.getUserId(), "SHARE_CONSENT_WITHDRAWN", now, actor.getUserId());
        persistence.saveDocumentLink(actor, link);
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.sharing_consent_withdrawn")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(documentId.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Sharing consent withdrawn purpose=" + normalized)
                .build();
        logger.audit(audit);
        return link;
    }

    public List<DocumentLink> listSharingConsents(Actor actor, UUID documentId) {
        requireCaller(actor);
        requireDocumentReadable(actor, documentId);
        List<DocumentLink> all = persistence.listDocumentLinks(actor, documentId);
        List<DocumentLink> consents = new ArrayList<DocumentLink>();
        for (DocumentLink link : all) {
            if ("SHARE_CONSENT".equals(link.relation) || "SHARE_CONSENT_WITHDRAWN".equals(link.relation)) {
                consents.add(link);
            }
        }
        return consents;
    }

    // --- STM-06-EN-002 orphan storage cleanup ---

    public static final String ORPHAN_CONFIRMED = "CONFIRMED_ORPHAN";
    public static final String ORPHAN_REFERENCED = "REFERENCED";
    public static final String ORPHAN_CROSS_TENANT = "CROSS_TENANT";
    public static final String ORPHAN_AMBIGUOUS = "AMBIGUOUS";

    public static final String ORPHAN_DISPOSITION_RETAIN = "RETAIN";
    public static final String ORPHAN_DISPOSITION_CANDIDATE = "DELETE_CANDIDATE";
    public static final String ORPHAN_DISPOSITION_DELETED = "DELETED";
    public static final String ORPHAN_DISPOSITION_DELETE_FAILED = "DELETE_FAILED";

    public static class OrphanCleanupRequest {
        /** When false/null, report candidates only (dry-run). */
        public Boolean confirmExecute;
        /** Optional subset of object paths to evaluate/delete; null/empty = scan tenant prefix. */
        public List<String> objectPaths;
    }

    public static class OrphanCandidate {
        public final String objectPath;
        public final String classification;
        public final String disposition;

        public OrphanCandidate(String objectPath, String classification, String disposition) {
            this.objectPath = objectPath;
            this.classification = classification;
            this.disposition = disposition;
        }
    }

    public static class OrphanCleanupReport {
        public final boolean dryRun;
        public final String status;
        public final String tenantPrefix;
        public final int scannedCount;
        public final int confirmedOrphanCount;
        public final int referencedCount;
        public final int crossTenantCount;
        public final int ambiguousCount;
        public final int deletedCount;
        public final int deleteFailedCount;
        public final List<OrphanCandidate> candidates;

        public OrphanCleanupReport(boolean dryRun, String status, String tenantPrefix,
                                   int scannedCount, int confirmedOrphanCount, int referencedCount,
                                   int crossTenantCount, int ambiguousCount, int deletedCount,
                                   int deleteFailedCount, List<OrphanCandidate> candidates) {
            this.dryRun = dryRun;
            this.status = status;
            this.tenantPrefix = tenantPrefix;
            this.scannedCount = scannedCount;
            this.confirmedOrphanCount = confirmedOrphanCount;
            this.referencedCount = referencedCount;
            this.crossTenantCount = crossTenantCount;
            this.ambiguousCount = ambiguousCount;
            this.deletedCount = deletedCount;
            this.deleteFailedCount = deleteFailedCount;
            this.candidates = candidates == null
                    ? Collections.<OrphanCandidate>emptyList()
                    : Collections.unmodifiableList(new ArrayList<OrphanCandidate>(candidates));
        }
    }

    /**
     * Dry-run orphan identification under {@code tenants/{tenantId}/}.
     * Never deletes. College Admin only.
     */
    public OrphanCleanupReport scanStorageOrphans(Actor actor) {
        OrphanCleanupRequest req = new OrphanCleanupRequest();
        req.confirmExecute = Boolean.FALSE;
        return cleanupStorageOrphans(actor, req);
    }

    /**
     * Identify (and optionally delete) confirmed orphan objects under the caller's tenant prefix.
     * Ambiguous / cross-tenant / referenced objects are retained. Default is dry-run.
     */
    public OrphanCleanupReport cleanupStorageOrphans(Actor actor, OrphanCleanupRequest request) {
        requireCaller(actor);
        requireAdmin(actor);
        if (!objectStorage.isConfigured()) {
            throw new DocumentException(503, "STORAGE_NOT_CONFIGURED",
                    "Object storage is not configured; orphan cleanup is unavailable in this profile");
        }

        boolean execute = request != null && Boolean.TRUE.equals(request.confirmExecute);
        String tenantPrefix = "tenants/" + actor.getTenantId() + "/";
        String bucket = objectStorage.getDefaultBucket();

        Set<String> referenced;
        try {
            referenced = persistence.listReferencedStoragePaths(actor);
        } catch (RuntimeException e) {
            logger.warn("Orphan scan database failure tenant={} err={}", actor.getTenantId(), e.getMessage());
            throw new DocumentException(503, "DATABASE_UNAVAILABLE",
                    "Could not load referenced storage paths for orphan scan");
        }
        if (referenced == null) {
            referenced = Collections.emptySet();
        }

        LinkedHashSet<String> candidates = new LinkedHashSet<String>();
        boolean subsetMode = request != null && request.objectPaths != null && !request.objectPaths.isEmpty();
        if (subsetMode) {
            for (String raw : request.objectPaths) {
                if (raw != null && !raw.trim().isEmpty()) {
                    candidates.add(raw.trim());
                }
            }
        } else {
            try {
                List<String> listed = objectStorage.listObjectPaths(bucket, tenantPrefix);
                if (listed != null) {
                    for (String path : listed) {
                        if (path != null && !path.trim().isEmpty()) {
                            candidates.add(path.trim());
                        }
                    }
                }
            } catch (DocumentStorageException e) {
                logger.warn("Orphan scan storage list failure code={} pathLen={}",
                        e.getCode(), tenantPrefix.length());
                throw new DocumentException(503, "STORAGE_UNAVAILABLE",
                        "Could not list storage objects for orphan scan");
            }
        }

        List<OrphanCandidate> results = new ArrayList<OrphanCandidate>();
        int confirmed = 0;
        int referencedCount = 0;
        int crossTenant = 0;
        int ambiguous = 0;
        int deleted = 0;
        int deleteFailed = 0;

        for (String path : candidates) {
            String classification = classifyStoragePath(actor.getTenantId(), path, referenced);
            String disposition = ORPHAN_DISPOSITION_RETAIN;
            if (ORPHAN_CONFIRMED.equals(classification)) {
                confirmed++;
                disposition = ORPHAN_DISPOSITION_CANDIDATE;
                if (execute) {
                    try {
                        objectStorage.deleteObject(bucket, path);
                        disposition = ORPHAN_DISPOSITION_DELETED;
                        deleted++;
                    } catch (DocumentStorageException e) {
                        disposition = ORPHAN_DISPOSITION_DELETE_FAILED;
                        deleteFailed++;
                        logger.warn("Orphan delete failed code={} pathLen={} tenant={}",
                                e.getCode(), path.length(), actor.getTenantId());
                    }
                }
            } else if (ORPHAN_REFERENCED.equals(classification)) {
                referencedCount++;
            } else if (ORPHAN_CROSS_TENANT.equals(classification)) {
                crossTenant++;
            } else {
                ambiguous++;
            }
            results.add(new OrphanCandidate(path, classification, disposition));
        }

        String status;
        if (!execute) {
            status = confirmed == 0 ? "NO_CANDIDATES" : "DRY_RUN";
        } else if (deleteFailed > 0 && deleted > 0) {
            status = "PARTIAL";
        } else if (deleteFailed > 0) {
            status = "FAILED";
        } else if (deleted == 0) {
            status = "NO_CANDIDATES";
        } else {
            status = "COMPLETED";
        }

        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action(execute ? "document.storage_orphan_cleanup" : "document.storage_orphan_scan")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STORAGE_ORPHAN")
                .resourceId(tenantPrefix)
                .correlationId(actor.getCorrelationId())
                .status(status)
                .severity(deleteFailed > 0 ? "WARN" : "INFO")
                .description("dryRun=" + (!execute)
                        + " scanned=" + candidates.size()
                        + " confirmed=" + confirmed
                        + " referenced=" + referencedCount
                        + " crossTenant=" + crossTenant
                        + " ambiguous=" + ambiguous
                        + " deleted=" + deleted
                        + " deleteFailed=" + deleteFailed)
                .build();
        logger.audit(audit);

        return new OrphanCleanupReport(!execute, status, tenantPrefix, candidates.size(), confirmed,
                referencedCount, crossTenant, ambiguous, deleted, deleteFailed, results);
    }

    /**
     * Lifecycle rule: confirmed orphan = object under caller's tenant prefix with no row in
     * documents or document_versions. Referenced (any status), cross-tenant, and ambiguous paths are retained.
     */
    static String classifyStoragePath(UUID tenantId, String objectPath, Set<String> referencedPaths) {
        if (objectPath == null || objectPath.trim().isEmpty()) {
            return ORPHAN_AMBIGUOUS;
        }
        String path = objectPath.trim();
        if (path.contains("..") || path.startsWith("/") || path.contains("//")) {
            return ORPHAN_AMBIGUOUS;
        }
        if (!path.startsWith("tenants/")) {
            return ORPHAN_AMBIGUOUS;
        }
        String[] parts = path.split("/");
        if (parts.length < 3 || !"tenants".equals(parts[0]) || parts[1] == null || parts[1].isEmpty()) {
            return ORPHAN_AMBIGUOUS;
        }
        UUID pathTenant;
        try {
            pathTenant = UUID.fromString(parts[1]);
        } catch (IllegalArgumentException e) {
            return ORPHAN_AMBIGUOUS;
        }
        if (!pathTenant.equals(tenantId)) {
            return ORPHAN_CROSS_TENANT;
        }
        if (referencedPaths != null && referencedPaths.contains(path)) {
            return ORPHAN_REFERENCED;
        }
        return ORPHAN_CONFIRMED;
    }

    // --- STM-06-EN-003 secure upload/download, validation, malware scan, signed URL ---

    public static class SignedDownloadUrl {
        public final UUID documentId;
        public final String storageBucket;
        public final String storagePath;
        public final String mimeType;
        public final long sizeBytes;
        public final String token;
        public final Instant expiresAt;
        public final String downloadPath;
        public final String scanStatus;
        public final boolean malwareLiveEndpoint;

        public SignedDownloadUrl(UUID documentId, String storageBucket, String storagePath, String mimeType,
                                 long sizeBytes, String token, Instant expiresAt, String downloadPath,
                                 String scanStatus, boolean malwareLiveEndpoint) {
            this.documentId = documentId;
            this.storageBucket = storageBucket;
            this.storagePath = storagePath;
            this.mimeType = mimeType;
            this.sizeBytes = sizeBytes;
            this.token = token;
            this.expiresAt = expiresAt;
            this.downloadPath = downloadPath;
            this.scanStatus = scanStatus;
            this.malwareLiveEndpoint = malwareLiveEndpoint;
        }
    }

    public SignedDownloadUrl issueSignedDownloadUrl(Actor actor, UUID documentId) {
        requireCaller(actor);
        StudentDocument doc = requireDocumentReadable(actor, documentId);
        requireScanClean(actor, documentId);
        String scanStatus = latestScanStatus(actor, documentId);
        long exp = Instant.now().getEpochSecond() + SIGNED_URL_TTL_SECONDS;
        String token = signedDownloadTokenService.issue(doc.id, actor.getTenantId(), actor.getUserId(), exp);
        Instant expiresAt = Instant.ofEpochSecond(exp);
        String downloadPath = "/api/v1/documents/download?token=" + token;
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.signed_url_issued")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(documentId.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("Signed download URL issued expiresAt=" + expiresAt + " scanStatus=" + scanStatus)
                .build();
        logger.audit(audit);
        return new SignedDownloadUrl(doc.id, doc.storageBucket, doc.storagePath, doc.mimeType, doc.sizeBytes,
                token, expiresAt, downloadPath, scanStatus, malwareScanAdapter.isLiveEndpointAvailable());
    }

    public SignedDownloadUrl resolveSignedDownload(Actor actor, String token) {
        requireCaller(actor);
        SignedDownloadTokenService.ParsedToken parsed = parseSignedToken(actor, token);
        StudentDocument doc = requireDocumentReadable(actor, parsed.documentId);
        requireScanClean(actor, parsed.documentId);
        String scanStatus = latestScanStatus(actor, parsed.documentId);
        String downloadPath = "/api/v1/documents/download?token=" + token;
        return new SignedDownloadUrl(doc.id, doc.storageBucket, doc.storagePath, doc.mimeType, doc.sizeBytes,
                token, Instant.ofEpochSecond(parsed.expiresAtEpochSec), downloadPath, scanStatus,
                malwareScanAdapter.isLiveEndpointAvailable());
    }

    /**
     * STM-06-EN-002: After signed-token check, stream object bytes through the service.
     * Does not issue Supabase signed URLs to clients. Fail-closed unless malware scan is CLEAN.
     */
    public DocumentDownloadPayload downloadDocumentBytes(Actor actor, String token) {
        requireCaller(actor);
        SignedDownloadTokenService.ParsedToken parsed = parseSignedToken(actor, token);
        StudentDocument doc = requireDocumentReadable(actor, parsed.documentId);
        requireScanClean(actor, parsed.documentId);
        if (!objectStorage.isConfigured()) {
            throw new DocumentException(503, "STORAGE_NOT_CONFIGURED",
                    "Object storage is not configured; bytes cannot be downloaded in this profile");
        }
        try {
            byte[] bytes = objectStorage.getObject(doc.storageBucket, doc.storagePath);
            String fileName = doc.storagePath.contains("/")
                    ? doc.storagePath.substring(doc.storagePath.lastIndexOf('/') + 1)
                    : "document";
            AuditEvent audit = AuditEvent.builder()
                    .tenantId(actor.getTenantId().toString())
                    .action("document.bytes_downloaded")
                    .principalId(actor.getUserId().toString())
                    .principalRole(actor.getRole())
                    .resourceType("STUDENT_DOCUMENT")
                    .resourceId(doc.id.toString())
                    .correlationId(actor.getCorrelationId())
                    .status("SUCCESS")
                    .severity("INFO")
                    .description("Document bytes streamed via service pathLen=" + doc.storagePath.length())
                    .build();
            logger.audit(audit);
            return new DocumentDownloadPayload(doc.id, doc.storagePath, doc.mimeType, fileName, bytes);
        } catch (DocumentStorageException e) {
            throw new DocumentException(503, e.getCode(), "Object storage get failed: " + e.getMessage());
        }
    }

    private SignedDownloadTokenService.ParsedToken parseSignedToken(Actor actor, String token) {
        SignedDownloadTokenService.ParsedToken parsed;
        try {
            parsed = signedDownloadTokenService.parseAndVerify(token);
        } catch (IllegalArgumentException ex) {
            throw new DocumentException(403, "SIGNED_URL_INVALID", ex.getMessage());
        }
        if (Instant.now().getEpochSecond() > parsed.expiresAtEpochSec) {
            throw new DocumentException(403, "SIGNED_URL_EXPIRED", "Signed download URL has expired");
        }
        if (!actor.getTenantId().equals(parsed.tenantId) || !actor.getUserId().equals(parsed.userId)) {
            throw new DocumentException(403, "SIGNED_URL_ACTOR_MISMATCH", "Signed URL is not valid for this caller");
        }
        return parsed;
    }

    public List<DocumentLink> listSecurityScans(Actor actor, UUID documentId) {
        requireCaller(actor);
        requireDocumentReadable(actor, documentId);
        List<DocumentLink> all = persistence.listDocumentLinks(actor, documentId);
        List<DocumentLink> scans = new ArrayList<DocumentLink>();
        for (DocumentLink link : all) {
            if (isScanRelation(link.relation)) {
                scans.add(link);
            }
        }
        return scans;
    }

    /**
     * Idempotent scan trigger for an already-registered document (duplicate-safe).
     * Concurrent SCANNING transitions are rejected with 409.
     */
    public String requestMalwareScan(Actor actor, UUID documentId) {
        requireCaller(actor);
        if (!(actor.isCollegeAdmin() || actor.isRegistrar())) {
            throw new DocumentException(403, "FORBIDDEN", "Only College Admin or Registrar may request a malware rescan");
        }
        StudentDocument doc = requireDocumentReadable(actor, documentId);
        String current = latestScanStatus(actor, documentId);
        if (isScanCleanStatus(current)) {
            return current;
        }
        if (SCAN_SCANNING.equals(current)) {
            throw new DocumentException(409, "SCAN_IN_PROGRESS", "Malware scan already in progress for this document");
        }
        byte[] bytes = null;
        if (objectStorage.isConfigured() && doc.storagePath != null) {
            try {
                bytes = objectStorage.getObject(doc.storageBucket, doc.storagePath);
            } catch (DocumentStorageException e) {
                recordScanState(actor, documentId, SCAN_FAILED, "document.malware_scan_failed");
                throw new DocumentException(503, "STORAGE_UNAVAILABLE",
                        "Could not load object bytes for malware scan");
            }
        }
        recordScanState(actor, documentId, SCAN_PENDING, "document.malware_scan_pending");
        return executeMalwareScanLifecycle(actor, documentId, extractFileName(doc.storagePath),
                doc.mimeType, doc.checksumSha256, doc.sizeBytes, bytes);
    }

    private String executeMalwareScanLifecycle(Actor actor, UUID documentId, String fileName, String mimeType,
                                               String checksum, long sizeBytes, byte[] contentBytes) {
        Object lock = scanLocks.computeIfAbsent(documentId, new java.util.function.Function<UUID, Object>() {
            @Override
            public Object apply(UUID id) {
                return new Object();
            }
        });
        synchronized (lock) {
            try {
                String current = latestScanStatusInternal(actor, documentId);
                if (SCAN_SCANNING.equals(current)) {
                    throw new DocumentException(409, "SCAN_IN_PROGRESS",
                            "Malware scan already in progress for this document");
                }
                if (isScanCleanStatus(current) && !SCAN_PENDING.equals(current)) {
                    // Duplicate request after CLEAN: idempotent no-op
                    return current;
                }
                recordScanState(actor, documentId, SCAN_SCANNING, "document.malware_scan_started");
                try {
                    ControlledMalwareScanAdapter.ScanResult result =
                            malwareScanAdapter.scan(fileName, mimeType, checksum, sizeBytes, contentBytes);
                    if (result == null || result.verdict == null || result.verdict.trim().isEmpty()) {
                        recordScanState(actor, documentId, SCAN_FAILED, "document.malware_scan_failed");
                        return SCAN_FAILED;
                    }
                    if (result.clean && "CLEAN".equalsIgnoreCase(result.verdict.trim())) {
                        recordScanState(actor, documentId, SCAN_CLEAN, "document.malware_scan_completed");
                        return SCAN_CLEAN;
                    }
                    recordScanState(actor, documentId, SCAN_INFECTED, "document.malware_scan_completed");
                    return SCAN_INFECTED;
                } catch (MalwareScanException e) {
                    recordScanState(actor, documentId, SCAN_FAILED, "document.malware_scan_failed");
                    logger.warn("Malware scan failed code={} docId={}", e.getCode(), documentId);
                    return SCAN_FAILED;
                }
            } finally {
                scanLocks.remove(documentId, lock);
            }
        }
    }

    private void recordScanState(Actor actor, UUID documentId, String state, String auditAction) {
        // Monotonic nanos so PENDING → SCANNING → terminal remain ordered when wall-clock is equal
        Instant now = Instant.now().plusNanos(scanEventClock.incrementAndGet());
        DocumentLink scanLink = new DocumentLink(
                UUID.randomUUID(),
                actor.getTenantId(),
                documentId,
                "SECURITY_SCAN",
                actor.getUserId(),
                state,
                now,
                actor.getUserId()
        );
        persistence.saveDocumentLink(actor, scanLink);
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action(auditAction)
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("STUDENT_DOCUMENT")
                .resourceId(documentId.toString())
                .correlationId(actor.getCorrelationId())
                .status(state)
                .severity(SCAN_FAILED.equals(state) || SCAN_INFECTED.equals(state) ? "WARN" : "INFO")
                .description("malwareScanState=" + state)
                .build();
        logger.audit(audit);
    }

    private void requireScanClean(Actor actor, UUID documentId) {
        String status = latestScanStatus(actor, documentId);
        if (isScanCleanStatus(status)) {
            return;
        }
        if (SCAN_INFECTED.equals(status) || SCAN_INFECTED_LEGACY.equals(status)) {
            throw new DocumentException(403, "DOCUMENT_QUARANTINED",
                    "Infected/quarantined documents cannot be retrieved or approved");
        }
        if (SCAN_PENDING.equals(status) || SCAN_SCANNING.equals(status)) {
            throw new DocumentException(403, "DOCUMENT_SCAN_PENDING",
                    "Document is not eligible until malware scan completes (state=" + status + ")");
        }
        if (SCAN_FAILED.equals(status)) {
            throw new DocumentException(403, "DOCUMENT_SCAN_FAILED",
                    "Document malware scan failed; not treated as CLEAN");
        }
        throw new DocumentException(403, "DOCUMENT_SCAN_PENDING",
                "Document is not eligible until malware scan is CLEAN (state=" + status + ")");
    }

    static boolean isScanCleanStatus(String status) {
        return SCAN_CLEAN.equals(status) || SCAN_CLEAN_LEGACY.equals(status);
    }

    static boolean isScanRelation(String relation) {
        return SCAN_PENDING.equals(relation)
                || SCAN_SCANNING.equals(relation)
                || SCAN_CLEAN.equals(relation)
                || SCAN_INFECTED.equals(relation)
                || SCAN_FAILED.equals(relation)
                || SCAN_CLEAN_LEGACY.equals(relation)
                || SCAN_INFECTED_LEGACY.equals(relation);
    }

    private String latestScanStatus(Actor actor, UUID documentId) {
        return latestScanStatusInternal(actor, documentId);
    }

    private String latestScanStatusInternal(Actor actor, UUID documentId) {
        List<DocumentLink> all = persistence.listDocumentLinks(actor, documentId);
        DocumentLink newest = null;
        for (DocumentLink link : all) {
            if (link == null || !isScanRelation(link.relation)) {
                continue;
            }
            if (newest == null) {
                newest = link;
                continue;
            }
            if (link.createdAt != null && newest.createdAt != null
                    && link.createdAt.isAfter(newest.createdAt)) {
                newest = link;
            } else if (link.createdAt != null && newest.createdAt != null
                    && link.createdAt.equals(newest.createdAt)) {
                // Prefer the first row when list is newest-first (postgres/in-memory)
                // already captured; keep newest
            }
        }
        return newest == null ? SCAN_PENDING : newest.relation;
    }

    private static String extractFileName(String storagePath) {
        if (storagePath == null || storagePath.trim().isEmpty()) {
            return "document";
        }
        int idx = storagePath.lastIndexOf('/');
        return idx >= 0 && idx < storagePath.length() - 1 ? storagePath.substring(idx + 1) : storagePath;
    }

    private String validateSecureUpload(String mimeType, Long sizeBytes, String fileName) {
        if (mimeType == null || !ALLOWED_MIME_TYPES.contains(mimeType.trim().toLowerCase(Locale.ROOT))) {
            throw new DocumentException(422, "UNSUPPORTED_MIME_TYPE",
                    "MIME type '" + mimeType + "' is not supported. Allowed: PDF, JPEG, PNG, WEBP");
        }
        if (sizeBytes == null || sizeBytes <= 0) {
            throw new DocumentException(422, "INVALID_FILE_SIZE", "File size must be greater than 0 bytes");
        }
        if (sizeBytes > MAX_FILE_SIZE_BYTES) {
            throw new DocumentException(422, "FILE_TOO_LARGE",
                    "File size (" + sizeBytes + " bytes) exceeds maximum limit of " + MAX_FILE_SIZE_BYTES + " bytes (10MB)");
        }
        sanitizeFileName(fileName, mimeType.trim().toLowerCase(Locale.ROOT));
        return mimeType.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Decodes optional contentBase64. When storage is configured, bytes are required.
     * Metadata-only is allowed only when storage is not configured (in-memory/test profile).
     */
    private byte[] decodeAndValidateContent(UploadStudentDocumentRequest req, String mimeType) {
        boolean hasContent = req.contentBase64 != null && !req.contentBase64.trim().isEmpty();
        if (objectStorage.isConfigured() && !hasContent) {
            throw new DocumentException(422, "CONTENT_REQUIRED",
                    "contentBase64 is required when object storage is configured");
        }
        if (!hasContent) {
            return null;
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(req.contentBase64.trim().replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new DocumentException(422, "INVALID_CONTENT_BASE64", "contentBase64 is not valid Base64");
        }
        if (bytes.length != req.sizeBytes.longValue()) {
            throw new DocumentException(422, "SIZE_MISMATCH",
                    "Decoded content length (" + bytes.length + ") does not equal sizeBytes (" + req.sizeBytes + ")");
        }
        if (!magicMatchesMime(bytes, mimeType)) {
            throw new DocumentException(422, "MIME_SIGNATURE_MISMATCH",
                    "File signature does not match declared mimeType " + mimeType);
        }
        return bytes;
    }

    private static boolean magicMatchesMime(byte[] bytes, String mimeType) {
        if (bytes == null || bytes.length < 4) {
            return false;
        }
        if ("application/pdf".equals(mimeType)) {
            return bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46; // %PDF
        }
        if ("image/jpeg".equals(mimeType)) {
            return (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        }
        if ("image/png".equals(mimeType)) {
            return (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47;
        }
        if ("image/webp".equals(mimeType)) {
            if (bytes.length < 12) {
                return false;
            }
            return bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
        }
        return false;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new DocumentException(500, "CHECKSUM_COMPUTE_FAILED", "Unable to compute SHA-256");
        }
    }

    private static String normalizeChecksum(String checksum) {
        String c = checksum.trim();
        if (c.toLowerCase(Locale.ROOT).startsWith("sha256:")) {
            c = c.substring("sha256:".length()).trim();
        }
        return c.toLowerCase(Locale.ROOT);
    }

    private String sanitizeFileName(String fileName, String mimeType) {
        String name = (fileName == null || fileName.trim().isEmpty()) ? defaultFileNameForMime(mimeType) : fileName.trim();
        if (name.contains("..") || name.contains("/") || name.contains("\\") || name.contains("\0")) {
            throw new DocumentException(422, "INVALID_FILE_NAME", "File name must not contain path separators or traversal");
        }
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            throw new DocumentException(422, "INVALID_FILE_EXTENSION", "File name must include a valid extension");
        }
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (BLOCKED_EXTENSIONS.contains(ext)) {
            throw new DocumentException(422, "BLOCKED_FILE_EXTENSION", "Executable or script extensions are not allowed");
        }
        if (!extensionMatchesMime(ext, mimeType)) {
            throw new DocumentException(422, "MIME_EXTENSION_MISMATCH",
                    "File extension ." + ext + " does not match MIME type " + mimeType);
        }
        return name;
    }

    private static String defaultFileNameForMime(String mimeType) {
        if ("image/jpeg".equals(mimeType)) {
            return "document.jpg";
        }
        if ("image/png".equals(mimeType)) {
            return "document.png";
        }
        if ("image/webp".equals(mimeType)) {
            return "document.webp";
        }
        return "document.pdf";
    }

    private static boolean extensionMatchesMime(String ext, String mimeType) {
        if ("application/pdf".equals(mimeType)) {
            return "pdf".equals(ext);
        }
        if ("image/jpeg".equals(mimeType)) {
            return "jpg".equals(ext) || "jpeg".equals(ext);
        }
        if ("image/png".equals(mimeType)) {
            return "png".equals(ext);
        }
        if ("image/webp".equals(mimeType)) {
            return "webp".equals(ext);
        }
        return false;
    }

    private StudentDocument requireDocumentReadable(Actor actor, UUID documentId) {
        if (documentId == null) {
            throw new DocumentException(422, "MISSING_DOCUMENT_ID", "Document ID is required");
        }
        StudentDocument doc = persistence.findStudentDocumentById(actor, documentId);
        if (doc == null) {
            throw new DocumentException(404, "DOCUMENT_NOT_FOUND", "Document not found: " + documentId);
        }
        if (actor.isStudent() && !actor.getUserId().equals(doc.ownerId)) {
            throw new DocumentException(403, "FORBIDDEN", "Unauthorized access to document");
        }
        return doc;
    }

    private void requireCaller(Actor actor) {
        if (actor == null || actor.getTenantId() == null || actor.getUserId() == null) {
            throw new DocumentException(401, "UNAUTHENTICATED", "Authenticated caller identity required");
        }
    }

    /** College Admin for catalogue/config (US-001). Registrar does not inherit Academic Admin rights (D12d). */
    private void requireAdmin(Actor actor) {
        if (!actor.isCollegeAdmin()) {
            logger.warn("Unauthorized document type configuration attempt by role={}", actor.getRole());
            throw new DocumentException(403, "FORBIDDEN",
                    "College Admin role required to configure document types");
        }
    }

    private void requireRegistrarCampus(Actor actor) {
        if (!actor.isRegistrar()) {
            logger.warn("Registrar action denied for role={}", actor.getRole());
            throw new DocumentException(403, "REGISTRAR_FORBIDDEN",
                    "Catalogue role R31 Registrar required");
        }
        if (actor.getCollegeId() == null) {
            throw new DocumentException(403, "CAMPUS_SCOPE_REQUIRED",
                    "Assigned campus (college_id) is required for Registrar actions");
        }
    }

    private void requireDelegationForApproveReject(Actor actor) {
        if (!delegationPort.hasActiveDelegation(actor.getTenantId(), actor.getUserId(), DELEGATION_APPROVE_KEY)) {
            throw new DocumentException(403, "DELEGATION_REQUIRED",
                    "Approve/reject requires an active IAM delegation for " + DELEGATION_APPROVE_KEY);
        }
    }

    private void requireCampusMatch(Actor actor, UUID resourceCollegeId) {
        if (resourceCollegeId != null && actor.getCollegeId() != null
                && !actor.getCollegeId().equals(resourceCollegeId)) {
            throw new DocumentException(403, "CAMPUS_SCOPE_DENIED",
                    "Registrar action denied outside assigned campus");
        }
    }

    // --- CADM-07 evidence storage binding (STM-06 owned bytes; no CADM-07 duplicate store) ---

    public static class Cadm07EvidenceResult {
        public final UUID documentId;
        public final String mimeType;
        public final long sizeBytes;
        public final String scanStatus;
        public final String classification;
        public final String module;

        public Cadm07EvidenceResult(UUID documentId, String mimeType, long sizeBytes, String scanStatus) {
            this.documentId = documentId;
            this.mimeType = mimeType;
            this.sizeBytes = sizeBytes;
            this.scanStatus = scanStatus;
            this.classification = CADM07_STORED_CLASSIFICATION;
            this.module = CADM07_MODULE;
        }
    }

    public static class Cadm07ZipExportResult {
        public final String token;
        public final Instant expiresAt;
        public final String downloadPath;
        public final int documentCount;
        public final long totalBytes;
        public final byte[] zipBytes;

        public Cadm07ZipExportResult(String token, Instant expiresAt, String downloadPath,
                                     int documentCount, long totalBytes, byte[] zipBytes) {
            this.token = token;
            this.expiresAt = expiresAt;
            this.downloadPath = downloadPath;
            this.documentCount = documentCount;
            this.totalBytes = totalBytes;
            this.zipBytes = zipBytes;
        }
    }

    public Cadm07EvidenceResult uploadCadm07Evidence(Actor actor, String controlRef, String fileName,
                                                     String mimeType, Long sizeBytes, String contentBase64) {
        requireCaller(actor);
        if (!(actor.isCollegeAdmin() || actor.isRegistrar())) {
            throw new DocumentException(403, "FORBIDDEN", "Only College Admin or Registrar may upload CADM-07 evidence");
        }
        if (actor.getCollegeId() == null) {
            throw new DocumentException(403, "CAMPUS_SCOPE_REQUIRED", "College scope is required for CADM-07 evidence");
        }
        DocumentType dt = ensureCadm07DocumentType(actor);
        UploadStudentDocumentRequest req = new UploadStudentDocumentRequest();
        req.documentTypeId = dt.id;
        req.studentId = actor.getUserId();
        req.collegeId = actor.getCollegeId();
        req.title = controlRef == null || controlRef.trim().isEmpty() ? "CADM-07 Evidence" : ("CADM-07 " + controlRef.trim());
        req.mimeType = mimeType;
        req.sizeBytes = sizeBytes;
        req.fileName = fileName;
        req.contentBase64 = contentBase64;
        StudentDocument doc = uploadStudentDocument(actor, req);
        String scanStatus = latestScanStatus(actor, doc.id);
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.cadm07_evidence_uploaded")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("CADM07_EVIDENCE")
                .resourceId(doc.id.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("CADM-07 evidence stored controlRef=" + controlRef + " scan=" + scanStatus)
                .build();
        logger.audit(audit);
        return new Cadm07EvidenceResult(doc.id, doc.mimeType, doc.sizeBytes, scanStatus);
    }

    public SignedDownloadUrl issueCadm07DownloadToken(Actor actor, UUID documentId) {
        requireCaller(actor);
        StudentDocument doc = requireDocumentReadable(actor, documentId);
        requireCampusMatch(actor, doc.collegeId);
        if (!isCadm07EvidenceDocument(doc)) {
            throw new DocumentException(403, "NOT_CADM07_EVIDENCE", "Document is not CADM-07 evidence");
        }
        if (hasLegalHold(actor, documentId)) {
            // Download still allowed under hold; deletion is blocked elsewhere.
            logger.info("CADM-07 download under legal hold documentId={}", documentId);
        }
        return issueSignedDownloadUrl(actor, documentId);
    }

    /**
     * HRM-06 Recruitment & Onboarding thin additive upload hook (G1-5):
     * Reuses STM-06 storage + doc.documents + scanStatus for resumes (PDF/DOCX <= 5MB),
     * offer letters, signed offers, and pre-joining verification proofs.
     */
    public Cadm07EvidenceResult uploadHrm06Document(Actor actor, String documentCategory, String fileName,
                                                    String mimeType, Long sizeBytes, String contentBase64) {
        requireCaller(actor);
        String roleUpper = actor.getRole() != null ? actor.getRole().toUpperCase() : "";
        boolean allowed = "HR_MANAGER".equals(roleUpper) || "R17".equals(roleUpper)
                || "HR_OFFICER".equals(roleUpper) || "R18".equals(roleUpper)
                || "CANDIDATE".equals(roleUpper) || "R40".equals(roleUpper) || "R30".equals(roleUpper)
                || "FACULTY".equals(roleUpper) || "R10".equals(roleUpper)
                || "HOD".equals(roleUpper) || "R08".equals(roleUpper)
                || "PRINCIPAL".equals(roleUpper) || "R05".equals(roleUpper)
                || actor.isCollegeAdmin() || actor.isRegistrar();
        if (!allowed) {
            throw new DocumentException(403, "FORBIDDEN", "Caller role is not permitted to upload HRM-06 documents");
        }
        String cat = documentCategory == null || documentCategory.trim().isEmpty() ? "RESUME" : documentCategory.trim().toUpperCase();
        if ("RESUME".equals(cat)) {
            boolean validMime = "application/pdf".equalsIgnoreCase(mimeType)
                    || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equalsIgnoreCase(mimeType);
            if (!validMime) {
                throw new DocumentException(422, "HRM06_INVALID_RESUME_MIME", "Resume must be PDF or DOCX");
            }
            if (sizeBytes != null && sizeBytes.longValue() > 5L * 1024L * 1024L) {
                throw new DocumentException(422, "HRM06_RESUME_TOO_LARGE", "Resume exceeds 5MB limit");
            }
        }
        DocumentType dt = ensureCadm07DocumentType(actor);
        UploadStudentDocumentRequest req = new UploadStudentDocumentRequest();
        req.documentTypeId = dt.id;
        req.studentId = actor.getUserId();
        req.collegeId = actor.getCollegeId();
        req.title = "HRM-06 " + cat;
        req.mimeType = mimeType;
        req.sizeBytes = sizeBytes;
        req.fileName = fileName;
        req.contentBase64 = contentBase64;
        StudentDocument doc = uploadStudentDocument(actor, req);
        String scanStatus = latestScanStatus(actor, doc.id);
        Cadm07EvidenceResult result = new Cadm07EvidenceResult(doc.id, doc.mimeType, doc.sizeBytes, scanStatus);
        result.module = "HRM-06";
        result.classification = "RESUME".equals(cat) ? "R3" : "R4";
        return result;
    }

    public SignedDownloadUrl issueHrm06DownloadToken(Actor actor, UUID documentId) {
        requireCaller(actor);
        String roleUpper = actor.getRole() != null ? actor.getRole().toUpperCase() : "";
        if ("COLLEGE_ADMIN".equals(roleUpper) || "R04".equals(roleUpper)) {
            throw new DocumentException(403, "FORBIDDEN", "R04 College Admin is restricted to R2 readiness (no HRM-06 document downloads)");
        }
        requireDocumentReadable(actor, documentId);
        return issueSignedDownloadUrl(actor, documentId);
    }

    /**
     * HRM-07 thin additive upload hook for exit letters, due-process notices, and clearance receipts.
     */
    public Cadm07EvidenceResult uploadHrm07Document(Actor actor, String documentCategory, String fileName,
                                                    String mimeType, Long sizeBytes, String contentBase64) {
        requireCaller(actor);
        String roleUpper = actor.getRole() != null ? actor.getRole().toUpperCase() : "";
        if ("COLLEGE_ADMIN".equals(roleUpper) || "R04".equals(roleUpper)
                || "AUDITOR".equals(roleUpper) || "R28".equals(roleUpper)) {
            throw new DocumentException(403, "FORBIDDEN", "Caller role is not permitted to upload HRM-07 documents");
        }
        String cat = documentCategory == null || documentCategory.trim().isEmpty() ? "EXIT_LETTER" : documentCategory.trim().toUpperCase();
        DocumentType dt = ensureCadm07DocumentType(actor);
        UploadStudentDocumentRequest req = new UploadStudentDocumentRequest();
        req.documentTypeId = dt.id;
        req.studentId = actor.getUserId();
        req.collegeId = actor.getCollegeId();
        req.title = "HRM-07 " + cat;
        req.mimeType = mimeType;
        req.sizeBytes = sizeBytes;
        req.fileName = fileName;
        req.contentBase64 = contentBase64;
        StudentDocument doc = uploadStudentDocument(actor, req);
        String scanStatus = latestScanStatus(actor, doc.id);
        Cadm07EvidenceResult result = new Cadm07EvidenceResult(doc.id, doc.mimeType, doc.sizeBytes, scanStatus);
        result.module = "HRM-07";
        result.classification = "E2";
        return result;
    }

    public SignedDownloadUrl issueHrm07DownloadToken(Actor actor, UUID documentId) {
        requireCaller(actor);
        String roleUpper = actor.getRole() != null ? actor.getRole().toUpperCase() : "";
        if ("COLLEGE_ADMIN".equals(roleUpper) || "R04".equals(roleUpper)) {
            throw new DocumentException(403, "FORBIDDEN", "R04 College Admin is restricted to E1 readiness (no HRM-07 exit letter downloads)");
        }
        requireDocumentReadable(actor, documentId);
        return issueSignedDownloadUrl(actor, documentId);
    }

    public Cadm07ZipExportResult exportCadm07Zip(Actor actor, List<UUID> documentIds, UUID trustedDepartmentId) {
        requireCaller(actor);
        if (!(actor.isCollegeAdmin() || actor.isRegistrar()
                || "R08".equals(actor.getRole()) || "HOD".equals(actor.getRole()))) {
            throw new DocumentException(403, "FORBIDDEN", "Not authorised for CADM-07 ZIP export");
        }
        if (actor.getCollegeId() == null) {
            throw new DocumentException(403, "CAMPUS_SCOPE_REQUIRED", "College scope required for ZIP export");
        }
        if (("R08".equals(actor.getRole()) || "HOD".equals(actor.getRole())) && trustedDepartmentId == null) {
            throw new DocumentException(403, "DEPARTMENT_SCOPE_REQUIRED",
                    "HOD ZIP export requires trusted department scope from CADM-07");
        }
        if (documentIds == null || documentIds.isEmpty()) {
            throw new DocumentException(422, "DOCUMENT_IDS_REQUIRED", "documentIds are required for ZIP export");
        }
        if (documentIds.size() > CADM07_ZIP_MAX_FILES) {
            throw new DocumentException(422, "ZIP_TOO_MANY_FILES",
                    "ZIP export limited to " + CADM07_ZIP_MAX_FILES + " files");
        }

        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        long total = 0L;
        int included = 0;
        try {
            java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(baos);
            for (UUID documentId : documentIds) {
                StudentDocument doc = requireDocumentReadable(actor, documentId);
                requireCampusMatch(actor, doc.collegeId);
                if (!actor.getCollegeId().equals(doc.collegeId)) {
                    throw new DocumentException(403, "CAMPUS_SCOPE_DENIED", "Document outside college scope");
                }
                if (!isCadm07EvidenceDocument(doc)) {
                    throw new DocumentException(403, "NOT_CADM07_EVIDENCE",
                            "ZIP entry is not CADM-07 evidence: " + documentId);
                }
                if (hasLegalHold(actor, documentId)) {
                    // Legal hold blocks deletion/purge; authorised download/ZIP remains allowed.
                    logger.info("CADM-07 ZIP entry under legal hold documentId={}", documentId);
                }
                requireScanClean(actor, documentId);
                byte[] bytes;
                try {
                    // Prefer authoritative object bytes (Supabase or in-process Fake after put).
                    bytes = objectStorage.getObject(doc.storageBucket, doc.storagePath);
                } catch (DocumentStorageException ex) {
                    if (!objectStorage.isConfigured()
                            && "OBJECT_NOT_FOUND".equals(ex.getCode())) {
                        // Local/test profile without durable object store — keep ZIP ACL path exercisable.
                        bytes = ("CADM07-PLACEHOLDER-" + documentId)
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    } else {
                        throw new DocumentException(503, "STORAGE_UNAVAILABLE",
                                "CADM-07 ZIP entry unavailable: " + ex.getMessage());
                    }
                }
                total += bytes.length;
                if (total > CADM07_ZIP_MAX_BYTES) {
                    throw new DocumentException(422, "ZIP_TOO_LARGE",
                            "ZIP export exceeds " + CADM07_ZIP_MAX_BYTES + " bytes");
                }
                String entryName = extractFileName(doc.storagePath);
                zos.putNextEntry(new java.util.zip.ZipEntry(documentId + "/" + entryName));
                zos.write(bytes);
                zos.closeEntry();
                included++;
            }
            zos.finish();
            zos.close();
        } catch (DocumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DocumentException(503, "ZIP_FAILED", "Failed to build CADM-07 ZIP: " + ex.getMessage());
        }

        long exp = Instant.now().getEpochSecond() + CADM07_ZIP_TTL_SECONDS;
        // Token bound to first document id as anchor; ZIP bytes returned for immediate CADM-07 orchestration.
        UUID anchor = documentIds.get(0);
        String token = signedDownloadTokenService.issue(anchor, actor.getTenantId(), actor.getUserId(), exp);
        Instant expiresAt = Instant.ofEpochSecond(exp);
        String downloadPath = "/api/v1/documents/cadm07/export-zip/download?token=" + token;
        AuditEvent audit = AuditEvent.builder()
                .tenantId(actor.getTenantId().toString())
                .action("document.cadm07_zip_exported")
                .principalId(actor.getUserId().toString())
                .principalRole(actor.getRole())
                .resourceType("CADM07_ZIP")
                .resourceId(anchor.toString())
                .correlationId(actor.getCorrelationId())
                .status("SUCCESS")
                .severity("INFO")
                .description("CADM-07 ZIP files=" + included + " bytes=" + total
                        + (trustedDepartmentId == null ? "" : " trustedDept=" + trustedDepartmentId))
                .build();
        logger.audit(audit);
        return new Cadm07ZipExportResult(token, expiresAt, downloadPath, included, total, baos.toByteArray());
    }

    public boolean hasLegalHold(Actor actor, UUID documentId) {
        List<DocumentLink> links = persistence.listDocumentLinks(actor, documentId);
        for (DocumentLink link : links) {
            if (LEGAL_HOLD_RELATION.equalsIgnoreCase(link.relation)) {
                return true;
            }
        }
        return false;
    }

    public void placeLegalHold(Actor actor, UUID documentId) {
        requireCaller(actor);
        if (!(actor.isCollegeAdmin() || actor.isRegistrar())) {
            throw new DocumentException(403, "FORBIDDEN", "Only College Admin or Registrar may place legal hold");
        }
        requireDocumentReadable(actor, documentId);
        if (hasLegalHold(actor, documentId)) {
            return;
        }
        DocumentLink link = new DocumentLink(
                UUID.randomUUID(),
                actor.getTenantId(),
                documentId,
                "SYSTEM",
                actor.getUserId(),
                LEGAL_HOLD_RELATION,
                Instant.now(),
                actor.getUserId()
        );
        persistence.saveDocumentLink(actor, link);
    }

    private static boolean isCadm07EvidenceDocument(StudentDocument doc) {
        if (doc == null) {
            return false;
        }
        if (CADM07_DOCUMENT_TYPE_CODE.equals(doc.documentTypeCode)) {
            return true;
        }
        return CADM07_MODULE.equalsIgnoreCase(doc.classification)
                || CADM07_MODULE.equalsIgnoreCase(doc.documentTypeCode);
    }

    private DocumentType ensureCadm07DocumentType(Actor actor) {
        List<DocumentType> types = persistence.listDocumentTypes(actor, null, Boolean.TRUE);
        for (DocumentType existing : types) {
            if (CADM07_DOCUMENT_TYPE_CODE.equals(existing.code)) {
                return existing;
            }
        }
        ConfigureDocumentTypeRequest req = new ConfigureDocumentTypeRequest();
        req.code = CADM07_DOCUMENT_TYPE_CODE;
        req.name = "CADM-07 Compliance Evidence";
        req.category = "COMPLIANCE";
        req.module = CADM07_MODULE;
        req.defaultClassification = CADM07_STORED_CLASSIFICATION;
        req.requiresSignature = false;
        // Do not invent a duration — permanent placeholder until Institute Administration publishes days.
        req.retentionPolicyCode = "RET_PERMANENT";
        req.isActive = true;
        return configureDocumentType(actor.asTenantAdmin(), req);
    }

    /**
     * Evaluates Institute Administration retention for CADM-07 evidence.
     * Never invents retention_days; unconfigured/unavailable policies preserve data.
     */
    public Map<String, Object> evaluateCadm07Retention(Actor actor, UUID documentId) {
        requireCaller(actor);
        StudentDocument doc = requireDocumentReadable(actor, documentId);
        requireCampusMatch(actor, doc.collegeId);
        com.campx.document.retention.InstituteRetentionPolicyResolver resolver =
                new com.campx.document.retention.InstituteRetentionPolicyResolver();
        com.campx.document.retention.InstituteRetentionPolicyResolver.PolicyDecision decision =
                resolver.resolveCadm07Evidence(actor);
        boolean legalHold = hasLegalHold(actor, documentId);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("documentId", documentId.toString());
        out.put("classification", doc.classification);
        out.put("resolution", decision.resolution.name());
        out.put("policyCode", decision.policyCode);
        out.put("retentionDays", decision.retentionDays);
        out.put("action", decision.action);
        out.put("message", decision.message);
        out.put("legalHold", Boolean.valueOf(legalHold));
        out.put("deletionAllowed", Boolean.valueOf(
                !legalHold && decision.resolution == com.campx.document.retention.InstituteRetentionPolicyResolver.Resolution.CONFIGURED));
        return out;
    }

    /**
     * Authorised CADM-07 evidence deletion — blocked by legal hold and unconfigured retention.
     * CADM-07 metadata service must not delete STM-06 bytes itself; this is the storage-owned path.
     */
    public Map<String, Object> deleteCadm07EvidenceIfPolicyAllows(Actor actor, UUID documentId) {
        requireCaller(actor);
        if (!(actor.isCollegeAdmin() || actor.isRegistrar())) {
            throw new DocumentException(403, "FORBIDDEN", "Only College Admin or Registrar may delete CADM-07 evidence");
        }
        Map<String, Object> evaluation = evaluateCadm07Retention(actor, documentId);
        if (Boolean.TRUE.equals(evaluation.get("legalHold"))) {
            throw new DocumentException(409, "LEGAL_HOLD_ACTIVE",
                    "Legal hold prevents ordinary deletion of this evidence object");
        }
        if (!Boolean.TRUE.equals(evaluation.get("deletionAllowed"))) {
            throw new DocumentException(409, "RETENTION_POLICY_UNCONFIGURED",
                    String.valueOf(evaluation.get("message")));
        }
        // Policy configured — soft-delete / quarantine path would run here when owner publishes days.
        // Until a concrete disposal adapter is authorised, refuse hard delete and record the gate.
        throw new DocumentException(409, "RETENTION_DISPOSAL_NOT_WIRED",
                "Retention duration is configured but disposal adapter is not authorised for automatic delete. Data preserved.");
    }
}
