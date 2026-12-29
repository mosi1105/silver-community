package canteen_backend;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record OrderCreateRequest(
        String archiveId,
        LocalDate mealDate,
        String mealType,
        String setMealId,
        String diningType,
        String dietReq,
        String addressId,
        LocalDateTime expectTime,
        Boolean confirmConflict,
        Boolean payConfirmed
) {
}