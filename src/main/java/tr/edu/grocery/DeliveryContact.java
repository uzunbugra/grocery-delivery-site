package tr.edu.grocery;

/**
 * Where and whom to deliver to (SR-15). Placement checks that both values are present; seeds, tests
 * and demos use synthetic values only. Never returned in order responses (docs/ORDERS_API.md, #46).
 */
public record DeliveryContact(String address, String phone) {
}
