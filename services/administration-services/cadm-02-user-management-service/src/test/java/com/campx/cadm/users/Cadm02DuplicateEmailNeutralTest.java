package com.campx.cadm.users;

import com.campx.cadm.users.repository.PostgresUserProfileRepository;
import com.campx.cadm.users.service.Cadm02DomainService;
import org.junit.Assert;
import org.junit.Test;

import java.util.Locale;
import java.util.Map;

/**
 * CADM-02-US-021 — duplicate email refusal is location-neutral.
 */
public class Cadm02DuplicateEmailNeutralTest {

    @Test
    public void refusalMessageIsIdenticalAndLocationBlind() {
        Map<String, Object> sameCollege = Cadm02DomainService.neutralEmailRefusal("idem-same");
        Map<String, Object> otherCollege = Cadm02DomainService.neutralEmailRefusal("idem-other");
        Map<String, Object> otherInstitute = Cadm02DomainService.neutralEmailRefusal("idem-inst");

        Assert.assertEquals(sameCollege.get("detail"), otherCollege.get("detail"));
        Assert.assertEquals(sameCollege.get("detail"), otherInstitute.get("detail"));
        Assert.assertEquals(sameCollege.get("errorCode"), otherCollege.get("errorCode"));
        Assert.assertEquals(Cadm02DomainService.EMAIL_UNAVAILABLE_CODE, sameCollege.get("errorCode"));
        Assert.assertEquals(Cadm02DomainService.NEUTRAL_EMAIL_REFUSAL, sameCollege.get("detail"));
        Assert.assertEquals(Boolean.FALSE, sameCollege.get("success"));
        Assert.assertEquals(Boolean.TRUE, sameCollege.get("neutral"));

        String detail = String.valueOf(sameCollege.get("detail")).toLowerCase(Locale.ROOT);
        Assert.assertFalse(detail.contains("college"));
        Assert.assertFalse(detail.contains("tenant"));
        Assert.assertFalse(detail.contains("institute"));
        Assert.assertFalse(detail.contains("institution"));
        Assert.assertFalse(detail.contains("already exists"));
    }

    @Test
    public void existsProbeSqlReturnsBooleanOnly() {
        String sql = PostgresUserProfileRepository.EMAIL_EXISTS_ANYWHERE_SQL.toLowerCase(Locale.ROOT);
        Assert.assertTrue(sql.contains("exists"));
        Assert.assertTrue(sql.contains("iam.user_profiles"));
        Assert.assertTrue(sql.contains("lower(email)"));
        Assert.assertFalse(sql.contains("college_id"));
        Assert.assertFalse(sql.contains("tenant_id"));
        Assert.assertFalse(sql.contains("select id"));
        Assert.assertFalse(sql.contains("select email"));
    }
}
