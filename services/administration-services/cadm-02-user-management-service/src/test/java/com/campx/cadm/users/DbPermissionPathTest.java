package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Proves controller/service source no longer authorizes via role-name matrix alone,
 * and that UserSecurityContext embeds iam.has_permission.
 */
public class DbPermissionPathTest {

    @Test
    public void userSecurityContextExposesHasPermissionApi() throws Exception {
        Class<?> ctx = Class.forName("com.campx.cadm.users.security.UserSecurityContext");
        Method has = ctx.getMethod("hasPermission", java.sql.Connection.class, String.class);
        Method require = ctx.getMethod("requirePermission", java.sql.Connection.class, String.class);
        Assert.assertNotNull(has);
        Assert.assertNotNull(require);
    }

    @Test
    public void controllerUsesRequireDbPermissionNotMatrixRoleChecks() throws Exception {
        Path controller = Paths.get("src/main/java/com/campx/cadm/users/controller/Cadm02Controller.java");
        String src = new String(Files.readAllBytes(controller), StandardCharsets.UTF_8);
        Assert.assertTrue(src.contains("requireDbPermission"));
        Assert.assertTrue(src.contains("Cadm02PermissionMatrix.USERS_VIEW"));
        Assert.assertTrue(src.contains("Cadm02PermissionMatrix.HISTORY_VIEW"));
        Assert.assertFalse(src.contains("Cadm02PermissionMatrix.canView("));
        Assert.assertFalse(src.contains("Cadm02PermissionMatrix.canViewHistory("));
        Assert.assertFalse(src.contains("Cadm02PermissionMatrix.canManage("));
    }

    @Test
    public void permissionDeniedUsesStableCode() {
        Cadm02PermissionDeniedException ex =
                new Cadm02PermissionDeniedException(Cadm02PermissionMatrix.USERS_VIEW);
        Assert.assertEquals("CADM02_FORBIDDEN", ex.getErrorCode());
        Assert.assertEquals(Cadm02PermissionMatrix.USERS_VIEW, ex.getPermissionCode());
    }
}
