package lk.dumindu.bookshop.service;

import lk.dumindu.bookshop.dao.AuthDAO;
import lk.dumindu.bookshop.model.Session;
import org.mindrot.jbcrypt.BCrypt;

public class AuthService {
    private final AuthDAO dao = new AuthDAO();

    public String loginStaff(String username,String password) throws Exception {
        var a=dao.findStaff(username);
        if(a==null || !a.active() || !BCrypt.checkpw(password,a.passwordHash())) throw new SecurityException("Invalid username or password.");
        Session.staff(a.id(),a.name(),a.role());
        return a.name();
    }
    public String loginCustomer(String email,String password) throws Exception {
        var a=dao.findCustomer(email);
        if(a==null || !a.active() || !BCrypt.checkpw(password,a.passwordHash())) throw new SecurityException("Invalid email or password.");
        Session.customer(a.id(),a.name());
        return a.name();
    }
    public void registerCustomer(String name,String email,String phone,String password) throws Exception {
        if(name==null || name.isBlank() || name.trim().length()>120) throw new IllegalArgumentException("Enter your name (maximum 120 characters).");
        if(email==null || !email.trim().matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$") || email.trim().length()>150) throw new IllegalArgumentException("Enter a valid email address.");
        if(password==null || password.length()<8) throw new IllegalArgumentException("Password must contain at least 8 characters.");
        if(phone!=null && phone.length()>30) throw new IllegalArgumentException("Phone number is too long.");
        dao.registerCustomer(name.trim(),email.trim().toLowerCase(),phone==null?"":phone.trim(),BCrypt.hashpw(password,BCrypt.gensalt(12)));
    }
}
