package com.campx.document;

import com.campx.document.intelligence.DocumentIntelligenceService;
import com.campx.document.persistence.InMemoryDocumentPersistence;
import com.campx.document.retention.InstituteRetentionPolicyResolver;
import com.campx.document.storage.DocumentStorageConfig;
import com.campx.document.storage.FakeDocumentObjectStorage;
import org.junit.Before;
import org.junit.Test;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

public class Cadm07RetentionPolicyTest {

    private DocumentDomainService domain;
    private Actor admin;

    @Before
    public void setUp() {
        domain = new DocumentDomainService(
                new InMemoryDocumentPersistence(),
                new DocumentIntelligenceService(),
                null,
                null,
                new FakeDocumentObjectStorage(DocumentStorageConfig.DEFAULT_BUCKET, true));
        admin = new Actor(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "R04", "a@t", "c");
    }

    @Test
    public void resolverReportsUnconfiguredWithoutInventingDays() {
        InstituteRetentionPolicyResolver resolver = new InstituteRetentionPolicyResolver(null);
        InstituteRetentionPolicyResolver.PolicyDecision d = resolver.resolveCadm07Evidence(admin);
        assertEquals(InstituteRetentionPolicyResolver.Resolution.UNCONFIGURED, d.resolution);
        assertNull(d.retentionDays);
        assertTrue(d.message.toLowerCase().contains("not configured") || d.message.toLowerCase().contains("preserved"));
    }

    @Test
    public void legalHoldBlocksDeletionAndUnconfiguredPolicyPreservesData() {
        byte[] pdf = "%PDF-1.4 ret".getBytes();
        DocumentDomainService.Cadm07EvidenceResult uploaded = domain.uploadCadm07Evidence(
                admin, "SEC-CTRL-001", "r.pdf", "application/pdf",
                (long) pdf.length, Base64.getEncoder().encodeToString(pdf));
        domain.placeLegalHold(admin, uploaded.documentId);
        Map<String, Object> eval = domain.evaluateCadm07Retention(admin, uploaded.documentId);
        assertEquals("UNCONFIGURED", String.valueOf(eval.get("resolution")));
        assertEquals(Boolean.TRUE, eval.get("legalHold"));
        assertEquals(Boolean.FALSE, eval.get("deletionAllowed"));
        try {
            domain.deleteCadm07EvidenceIfPolicyAllows(admin, uploaded.documentId);
            fail("expected legal hold block");
        } catch (DocumentException ex) {
            assertEquals("LEGAL_HOLD_ACTIVE", ex.getCode());
        }
    }
}
