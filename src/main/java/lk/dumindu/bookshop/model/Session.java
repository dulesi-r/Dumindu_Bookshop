package lk.dumindu.bookshop.model;

public final class Session {
    private static Session current;
    private final AccountType accountType;
    private final int id;
    private final String displayName;
    private final StaffRole staffRole;

    private Session(AccountType type, int id, String name, StaffRole role) {
        this.accountType = type; this.id = id; this.displayName = name; this.staffRole = role;
    }
    public static void customer(int id, String name) { current = new Session(AccountType.CUSTOMER, id, name, null); }
    public static void staff(int id, String name, StaffRole role) { current = new Session(AccountType.STAFF, id, name, role); }
    public static Session current() { return current; }
    public static void clear() { current = null; }
    public AccountType accountType() { return accountType; }
    public int id() { return id; }
    public String displayName() { return displayName; }
    public StaffRole staffRole() { return staffRole; }
    public boolean isCustomer() { return accountType == AccountType.CUSTOMER; }
    public boolean isStaff() { return accountType == AccountType.STAFF; }
}
