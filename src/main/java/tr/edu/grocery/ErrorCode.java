package tr.edu.grocery;

/** Machine-readable error codes proposed in SRS SR-05. The HTTP mapping is still open (Q-02). */
public enum ErrorCode {
    INVALID_CART, UNKNOWN_PRODUCT, INVALID_QUANTITY, INSUFFICIENT_STOCK, SLOT_UNAVAILABLE,
    ORDER_NOT_FOUND, CANCELLATION_NOT_ALLOWED
}
