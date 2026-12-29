package canteen_backend;

import java.math.BigDecimal;

public record SetMealRequest(
        String setName,
        String mealType,
        String content,
        BigDecimal price,
        String servingTime,
        Integer dailyLimit,
        String allergen,
        String dietTag
) {
}