package tr.edu.grocery;

/** Outcome of a placement attempt. A rejection never commits any change. */
public sealed interface PlacementResult {
    record Placed(Order order) implements PlacementResult {
    }

    /** {@code subject} names the affected product or slot, or is null for the whole cart. */
    record Rejected(ErrorCode code, String reason, String subject) implements PlacementResult {
    }
}
