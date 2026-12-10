package lk.dumindu.bookshop.service;

import lk.dumindu.bookshop.model.Session;
import lk.dumindu.bookshop.model.StaffRole;

/** Central role policy. UI visibility is convenience; every service operation must call require(). */
public final class PermissionService {
    public enum Permission { DASHBOARD, PRODUCTS_READ, PRODUCTS_WRITE, STOCK_WRITE, POS_SELL, SALES_READ, REFUNDS, CUSTOMERS_READ, CUSTOMERS_WRITE, SUPPLIERS_READ, SUPPLIERS_WRITE, PURCHASES_WRITE, PURCHASES_APPROVE, REPORTS_READ, USERS_WRITE, SETTINGS, AUDIT_READ, COD_ORDERS, REQUESTS_READ, REQUESTS_WRITE, EMPLOYEES_READ }
    private PermissionService() {}
    public static boolean allowed(Permission p) {
        Session s=Session.current(); if(s==null || !s.isStaff()) return false;
        StaffRole r=s.staffRole();
        if(r==StaffRole.MANAGER) return true;
        return switch(r) {
            case CASHIER -> p==Permission.DASHBOARD || p==Permission.PRODUCTS_READ || p==Permission.POS_SELL || p==Permission.SALES_READ || p==Permission.CUSTOMERS_READ || p==Permission.COD_ORDERS;
            case STOCK_KEEPER -> p==Permission.DASHBOARD || p==Permission.PRODUCTS_READ || p==Permission.PRODUCTS_WRITE || p==Permission.STOCK_WRITE;
            case PURCHASING_STAFF -> p==Permission.DASHBOARD || p==Permission.PRODUCTS_READ || p==Permission.SUPPLIERS_READ || p==Permission.SUPPLIERS_WRITE || p==Permission.PURCHASES_WRITE;
            default -> false;
        };
    }
    public static void require(Permission p) {
        if(!allowed(p)) throw new SecurityException("Your staff role does not have permission: "+p.name());
    }
}
