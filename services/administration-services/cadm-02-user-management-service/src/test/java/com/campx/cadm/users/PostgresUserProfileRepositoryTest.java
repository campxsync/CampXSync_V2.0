package com.campx.cadm.users;

import com.campx.cadm.users.repository.PostgresUserProfileRepository;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PostgresUserProfileRepositoryTest {

    @Test
    public void safeSelectExcludesCredentialLikeColumns() {
        String sql = PostgresUserProfileRepository.SAFE_SELECT_COLUMNS.toLowerCase();
        assertFalse(sql.contains("password"));
        assertFalse(sql.contains("token"));
        assertFalse(sql.contains("secret"));
        assertFalse(sql.contains("invite"));
        assertFalse(sql.contains("credential"));
        assertFalse(sql.contains("hash"));
        assertTrue(sql.contains("row_version"));
        assertTrue(sql.contains("email"));
        assertTrue(sql.contains("full_name"));
    }

    @Test
    public void listAndUpdateSqlAlwaysScopeByCollege() {
        assertTrue(PostgresUserProfileRepository.LIST_BY_COLLEGE_SQL.contains("college_id = ?"));
        assertTrue(PostgresUserProfileRepository.FIND_BY_ID_SQL.contains("college_id = ?"));
        assertTrue(PostgresUserProfileRepository.UPDATE_DISPLAY_SQL.contains("college_id = ?"));
        assertTrue(PostgresUserProfileRepository.UPDATE_DISPLAY_SQL.contains("row_version = ?"));
        assertTrue(PostgresUserProfileRepository.UPDATE_DISPLAY_SQL.contains("row_version = row_version + 1"));
    }

    @Test
    public void repositoryTargetsSharedUserProfilesTableOnly() {
        assertTrue(PostgresUserProfileRepository.LIST_BY_COLLEGE_SQL.contains("iam.user_profiles"));
        assertTrue(PostgresUserProfileRepository.FIND_BY_ID_SQL.contains("iam.user_profiles"));
        assertTrue(PostgresUserProfileRepository.UPDATE_DISPLAY_SQL.contains("iam.user_profiles"));
        assertTrue(PostgresUserProfileRepository.INSERT_INVITE_SQL.contains("iam.user_profiles"));
        assertTrue(PostgresUserProfileRepository.FIND_BY_EMAIL_SQL.contains("college_id = ?"));
        assertTrue(PostgresUserProfileRepository.EMAIL_EXISTS_ANYWHERE_SQL.contains("EXISTS"));
        assertFalse(PostgresUserProfileRepository.EMAIL_EXISTS_ANYWHERE_SQL.toLowerCase().contains("college_id"));
        assertFalse(PostgresUserProfileRepository.LIST_BY_COLLEGE_SQL.contains("cadm02."));
        assertFalse(PostgresUserProfileRepository.INSERT_INVITE_SQL.toLowerCase().contains("password"));
    }
}
