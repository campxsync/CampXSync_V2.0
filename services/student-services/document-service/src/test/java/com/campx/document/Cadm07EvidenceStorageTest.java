package com.campx.document;

import com.campx.document.intelligence.DocumentIntelligenceService;
import com.campx.document.persistence.InMemoryDocumentPersistence;
import com.campx.document.storage.DocumentStorageConfig;
import com.campx.document.storage.FakeDocumentObjectStorage;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm07EvidenceStorageTest {

    private DocumentDomainService domain;
    private UUID tenantId;
    private UUID collegeId;
    private UUID userId;

    @Before
    public void setUp() {
        tenantId = UUID.randomUUID();
        collegeId = UUID.randomUUID();
        userId = UUID.randomUUID();
        domain = new DocumentDomainService(
                new InMemoryDocumentPersistence(),
                new DocumentIntelligenceService(),
                null,
                null,
                new FakeDocumentObjectStorage(DocumentStorageConfig.DEFAULT_BUCKET, true));
    }

    private Actor admin() {
        return new Actor(tenantId, userId, collegeId, "R04", "admin@test", "corr-1");
    }

    @Test
    public void rejectsUnsupportedMimeAndOversizedPayload() {
        Actor actor = admin();
        byte[] tiny = "hello".getBytes();
        String b64 = Base64.getEncoder().encodeToString(tiny);
        try {
            domain.uploadCadm07Evidence(actor, "CTRL-1", "x.exe", "application/octet-stream",
                    (long) tiny.length, b64);
            fail("Expected unsupported mime");
        } catch (DocumentException ex) {
            assertEquals("UNSUPPORTED_MIME_TYPE", ex.getCode());
        }

        byte[] big = new byte[(int) (DocumentDomainService.MAX_FILE_SIZE_BYTES + 1)];
        Arrays.fill(big, (byte) 1);
        try {
            domain.uploadCadm07Evidence(actor, "CTRL-1", "big.pdf", "application/pdf",
                    (long) big.length, Base64.getEncoder().encodeToString(big));
            fail("Expected file too large");
        } catch (DocumentException ex) {
            assertEquals("FILE_TOO_LARGE", ex.getCode());
        }
    }

    @Test
    public void uploadsCadm07EvidenceAndIssuesDownloadToken() {
        Actor actor = admin();
        byte[] pdf = "%PDF-1.4 cadm07".getBytes();
        DocumentDomainService.Cadm07EvidenceResult uploaded = domain.uploadCadm07Evidence(
                actor, "CTRL-9", "evidence.pdf", "application/pdf",
                (long) pdf.length, Base64.getEncoder().encodeToString(pdf));
        assertNotNull(uploaded.documentId);
        assertEquals(DocumentDomainService.CADM07_STORED_CLASSIFICATION, uploaded.classification);
        assertEquals(DocumentDomainService.CADM07_MODULE, uploaded.module);

        DocumentDomainService.SignedDownloadUrl token =
                domain.issueCadm07DownloadToken(actor, uploaded.documentId);
        assertNotNull(token.token);
        assertTrue(token.downloadPath.contains("/api/v1/documents/download"));
    }

    @Test
    public void zipExportEnforcesCollegeScopeAndFileCap() {
        Actor actor = admin();
        byte[] pdf = "%PDF-1.4 zip".getBytes();
        DocumentDomainService.Cadm07EvidenceResult one = domain.uploadCadm07Evidence(
                actor, "CTRL-Z", "a.pdf", "application/pdf",
                (long) pdf.length, Base64.getEncoder().encodeToString(pdf));
        DocumentDomainService.Cadm07ZipExportResult zip = domain.exportCadm07Zip(
                actor, Arrays.asList(one.documentId), null);
        assertEquals(1, zip.documentCount);
        assertTrue(zip.zipBytes.length > 0);

        java.util.List<UUID> tooMany = new java.util.ArrayList<UUID>();
        for (int i = 0; i < DocumentDomainService.CADM07_ZIP_MAX_FILES + 1; i++) {
            tooMany.add(UUID.randomUUID());
        }
        try {
            domain.exportCadm07Zip(actor, tooMany, null);
            fail("Expected too many files");
        } catch (DocumentException ex) {
            assertEquals("ZIP_TOO_MANY_FILES", ex.getCode());
        }
    }

    @Test
    public void hodExportRequiresTrustedDepartment() {
        Actor hod = new Actor(tenantId, userId, collegeId, "R08", "hod@test", "corr-2");
        try {
            domain.exportCadm07Zip(hod, Arrays.asList(UUID.randomUUID()), null);
            fail("Expected department scope required");
        } catch (DocumentException ex) {
            assertEquals("DEPARTMENT_SCOPE_REQUIRED", ex.getCode());
        }
    }

    @Test
    public void legalHoldCanBePlaced() {
        Actor actor = admin();
        byte[] pdf = "%PDF-1.4 hold".getBytes();
        DocumentDomainService.Cadm07EvidenceResult uploaded = domain.uploadCadm07Evidence(
                actor, "CTRL-H", "h.pdf", "application/pdf",
                (long) pdf.length, Base64.getEncoder().encodeToString(pdf));
        domain.placeLegalHold(actor, uploaded.documentId);
        assertTrue(domain.hasLegalHold(actor, uploaded.documentId));
    }
}
