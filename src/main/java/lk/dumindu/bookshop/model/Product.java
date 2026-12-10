package lk.dumindu.bookshop.model;

public class Product {
    private final int id;
    private final String name;
    private final String category;
    private final String description;
    private final double price;
    private final int quantity;

    public Product(int id, String name, String category, String description, double price, int quantity) {
        this.id=id; this.name=name; this.category=category; this.description=description; this.price=price; this.quantity=quantity;
    }
    public int getId(){return id;}
    public String getName(){return name;}
    public String getCategory(){return category;}
    public String getDescription(){return description;}
    public double getPrice(){return price;}
    public int getQuantity(){return quantity;}
    @Override public String toString(){return name + " — LKR " + String.format("%.2f", price);}
}
