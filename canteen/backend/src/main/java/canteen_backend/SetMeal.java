package canteen_backend;

import java.math.BigDecimal;

public record SetMeal(
        String setMealId,
        String setName,
        String mealType,
        String content,
        BigDecimal price,
        String servingTime,
        Integer dailyLimit,
        String allergen,
        String dietTag,
        String status
) {
}