package com.propel.tiffin.data

enum class FoodType {
    VEG,
    NON_VEG
}

data class MenuItem(
    val day: String,
    val mainDish: String,
    val sideDish: String,
    val breadOrRice: String,
    val accompaniment: String
)

data class Kitchen(
    val id: String,
    val name: String,
    val cuisine: String,
    val pricePerTiffin: Double,
    val foodType: FoodType,
    val rating: Double,
    val sampleDeliveryWindows: List<String>,
    val weeklyMenu: List<MenuItem>
) {
    init {
        require(id.isNotBlank()) { "Kitchen id cannot be blank" }
        require(name.isNotBlank()) { "Kitchen name cannot be blank" }
        require(cuisine.isNotBlank()) { "Kitchen cuisine cannot be blank" }
        require(pricePerTiffin > 0) { "Price per tiffin must be positive" }
        require(rating in 0.0..5.0) { "Rating must be between 0.0 and 5.0" }
        require(weeklyMenu.size == 7) { "Weekly menu must contain exactly 7 days of entries" }
        require(sampleDeliveryWindows.isNotEmpty()) { "Delivery windows must not be empty" }
    }
}

sealed interface KitchenResult {
    object Loading : KitchenResult
    object Empty : KitchenResult
    data class Success(val kitchens: List<Kitchen>) : KitchenResult
    data class Error(val message: String, val throwable: Throwable? = null) : KitchenResult
}
