package lk.dumindu.bookshop.service;

import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.model.StaffRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PermissionServiceTest {
    @AfterEach void clearSession() { Session.clear(); }

    @Test void anonymousAndCustomerSessionsHaveNoStaffPermissions() {
        Session.clear();
        for (PermissionService.Permission permission : PermissionService.Permission.values())
            assertFalse(PermissionService.allowed(permission), "Anonymous must not have " + permission);
        Session.customer(10, "Test Customer");
        for (PermissionService.Permission permission : PermissionService.Permission.values())
            assertFalse(PermissionService.allowed(permission), "Customer must not have " + permission);
    }

    @Test void cashierCanCollectCodButCannotManageUsersOrSettings() {
        Session.staff(2, "Cashier", StaffRole.CASHIER);
        assertTrue(PermissionService.allowed(PermissionService.Permission.COD_ORDERS));
        assertTrue(PermissionService.allowed(PermissionService.Permission.POS_SELL));
        assertFalse(PermissionService.allowed(PermissionService.Permission.USERS_WRITE));
        assertFalse(PermissionService.allowed(PermissionService.Permission.SETTINGS));
        assertFalse(PermissionService.allowed(PermissionService.Permission.PURCHASES_APPROVE));
    }

    @Test void stockKeeperCannotCollectCodOrSellAtPos() {
        Session.staff(3, "Stock", StaffRole.STOCK_KEEPER);
        assertTrue(PermissionService.allowed(PermissionService.Permission.STOCK_WRITE));
        assertFalse(PermissionService.allowed(PermissionService.Permission.COD_ORDERS));
        assertFalse(PermissionService.allowed(PermissionService.Permission.POS_SELL));
    }

    @Test void purchasingStaffCannotApprovePurchaseOrders() {
        Session.staff(4, "Purchasing", StaffRole.PURCHASING_STAFF);
        assertTrue(PermissionService.allowed(PermissionService.Permission.PURCHASES_WRITE));
        assertFalse(PermissionService.allowed(PermissionService.Permission.PURCHASES_APPROVE));
        assertFalse(PermissionService.allowed(PermissionService.Permission.COD_ORDERS));
    }

    @Test void managerHasAllPermissions() {
        Session.staff(1, "Manager", StaffRole.MANAGER);
        for (PermissionService.Permission permission : PermissionService.Permission.values())
            assertTrue(PermissionService.allowed(permission), "Manager should have " + permission);
    }

    @Test void requireThrowsWhenPermissionIsDenied() {
        Session.staff(3, "Stock", StaffRole.STOCK_KEEPER);
        assertThrows(SecurityException.class, () -> PermissionService.require(PermissionService.Permission.COD_ORDERS));
    }
}
