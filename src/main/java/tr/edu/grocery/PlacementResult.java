package tr.edu.grocery;

import java.util.List;
import java.util.Objects;

/** Outcome of a placement attempt. A rejection never commits any change. */
public sealed interface PlacementResult {
    record Placed(Order order) implements PlacementResult {
    }

    /**
     * One problem the customer has to correct (SR-13, docs/ORDERS_API.md "Errors and cart recovery").
     * Exactly one of {@code productId}, {@code itemIndex}, {@code slotId} or {@code field} identifies
     * what is affected; all are null for a problem with the cart as a whole.
     */
    record Detail(ErrorCode code, String message, String productId, Integer itemIndex, String slotId,
                  String field) {
        public Detail {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(message, "message");
        }

        static Detail cart(ErrorCode code, String message) {
            return new Detail(code, message, null, null, null, null);
        }

        static Detail product(ErrorCode code, String message, String productId) {
            return new Detail(code, message, productId, null, null, null);
        }

        static Detail item(ErrorCode code, String message, int itemIndex) {
            return new Detail(code, message, null, itemIndex, null, null);
        }

        static Detail slot(ErrorCode code, String message, String slotId) {
            return new Detail(code, message, null, null, slotId, null);
        }

        static Detail field(ErrorCode code, String message, String field) {
            return new Detail(code, message, null, null, null, field);
        }

        /** The product, slot or field this detail names, or null. */
        public String subject() {
            return productId != null ? productId : slotId != null ? slotId : field;
        }
    }

    /**
     * Every problem found, in the contract order: unknown products, invalid quantities, insufficient
     * stock, then the slot; cart order within a code. {@link #code()} is the first detail's code.
     */
    record Rejected(List<Detail> details) implements PlacementResult {
        public Rejected {
            details = List.copyOf(details);
            if (details.isEmpty()) {
                throw new IllegalArgumentException("A rejection needs at least one detail");
            }
        }

        public ErrorCode code() {
            return details.get(0).code();
        }

        public String reason() {
            return details.get(0).message();
        }

        /** The first detail's product, slot or field, or null for the whole cart. */
        public String subject() {
            return details.get(0).subject();
        }
    }
}
