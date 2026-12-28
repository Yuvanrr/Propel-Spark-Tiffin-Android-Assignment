package com.propel.tiffin

import com.propel.tiffin.data.KitchenRepository
import com.propel.tiffin.data.KitchenResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KitchenRepositoryTest {

    @Test
    fun shippedKitchensAssetContainsTwelveValidUniqueKitchens() {
        val stream = javaClass.classLoader?.getResourceAsStream("kitchens.json")
        assertNotNull("kitchens.json must be available as a test resource", stream)
        val jsonString = stream!!.bufferedReader().use { it.readText() }

        val repository = KitchenRepository()
        val kitchens = repository.parseAndValidateJson(jsonString)

        assertEquals("Shipped asset must contain exactly 12 kitchens", 12, kitchens.size)

        val uniqueIds = kitchens.map { it.id }.toSet()
        assertEquals("All kitchen IDs must be unique", 12, uniqueIds.size)

        kitchens.forEach { kitchen ->
            assertTrue("Kitchen ID must not be blank", kitchen.id.isNotBlank())
            assertTrue("Kitchen name must not be blank", kitchen.name.isNotBlank())
            assertTrue("Cuisine must not be blank", kitchen.cuisine.isNotBlank())
            assertTrue("Price per tiffin must be positive", kitchen.pricePerTiffin > 0.0)
            assertTrue("Rating must be between 0.0 and 5.0", kitchen.rating in 0.0..5.0)
            assertEquals("Each kitchen must have a 7-day weekly menu", 7, kitchen.weeklyMenu.size)
            assertTrue("Sample delivery windows must not be empty", kitchen.sampleDeliveryWindows.isNotEmpty())
        }
    }

    @Test
    fun emptyJsonArrayMapsToEmptyResult() = runTest {
        val repository = KitchenRepository(
            dispatcher = Dispatchers.Unconfined,
            jsonProvider = { "[]" }
        )

        val result = repository.loadKitchens()
        assertEquals(KitchenResult.Empty, result)
    }

    @Test
    fun malformedJsonMapsToErrorNotEmpty() = runTest {
        val repository = KitchenRepository(
            dispatcher = Dispatchers.Unconfined,
            jsonProvider = { "{ not valid json" }
        )

        val result = repository.loadKitchens()
        assertTrue("Expected Error for malformed JSON, got $result", result is KitchenResult.Error)
    }

    @Test
    fun duplicateKitchenIdsMapToErrorNotEmpty() = runTest {
        val duplicateJson = """
            [
              {
                "id": "k1",
                "name": "Kitchen A",
                "cuisine": "North Indian",
                "pricePerTiffin": 120,
                "foodType": "VEG",
                "rating": 4.5,
                "sampleDeliveryWindows": ["12:00 PM - 1:00 PM"],
                "weeklyMenu": [
                  {"day": "Monday", "mainDish": "Dal", "sideDish": "Aloo", "breadOrRice": "Roti", "accompaniment": "Pickle"},
                  {"day": "Tuesday", "mainDish": "Dal", "sideDish": "Aloo", "breadOrRice": "Roti", "accompaniment": "Pickle"},
                  {"day": "Wednesday", "mainDish": "Dal", "sideDish": "Aloo", "breadOrRice": "Roti", "accompaniment": "Pickle"},
                  {"day": "Thursday", "mainDish": "Dal", "sideDish": "Aloo", "breadOrRice": "Roti", "accompaniment": "Pickle"},
                  {"day": "Friday", "mainDish": "Dal", "sideDish": "Aloo", "breadOrRice": "Roti", "accompaniment": "Pickle"},
                  {"day": "Saturday", "mainDish": "Dal", "sideDish": "Aloo", "breadOrRice": "Roti", "accompaniment": "Pickle"},
                  {"day": "Sunday", "mainDish": "Dal", "sideDish": "Aloo", "breadOrRice": "Roti", "accompaniment": "Pickle"}
                ]
              },
              {
                "id": "k1",
                "name": "Kitchen B",
                "cuisine": "South Indian",
                "pricePerTiffin": 130,
                "foodType": "VEG",
                "rating": 4.2,
                "sampleDeliveryWindows": ["12:00 PM - 1:00 PM"],
                "weeklyMenu": [
                  {"day": "Monday", "mainDish": "Sambar", "sideDish": "Poriyal", "breadOrRice": "Rice", "accompaniment": "Papad"},
                  {"day": "Tuesday", "mainDish": "Sambar", "sideDish": "Poriyal", "breadOrRice": "Rice", "accompaniment": "Papad"},
                  {"day": "Wednesday", "mainDish": "Sambar", "sideDish": "Poriyal", "breadOrRice": "Rice", "accompaniment": "Papad"},
                  {"day": "Thursday", "mainDish": "Sambar", "sideDish": "Poriyal", "breadOrRice": "Rice", "accompaniment": "Papad"},
                  {"day": "Friday", "mainDish": "Sambar", "sideDish": "Poriyal", "breadOrRice": "Rice", "accompaniment": "Papad"},
                  {"day": "Saturday", "mainDish": "Sambar", "sideDish": "Poriyal", "breadOrRice": "Rice", "accompaniment": "Papad"},
                  {"day": "Sunday", "mainDish": "Sambar", "sideDish": "Poriyal", "breadOrRice": "Rice", "accompaniment": "Papad"}
                ]
              }
            ]
        """.trimIndent()

        val repository = KitchenRepository(
            dispatcher = Dispatchers.Unconfined,
            jsonProvider = { duplicateJson }
        )

        val result = repository.loadKitchens()
        assertTrue("Expected Error for duplicate IDs, got $result", result is KitchenResult.Error)
    }

    @Test
    fun readExceptionMapsToErrorNotEmpty() = runTest {
        val repository = KitchenRepository(
            dispatcher = Dispatchers.Unconfined,
            jsonProvider = { throw IllegalStateException("Asset read failed") }
        )

        val result = repository.loadKitchens()
        assertTrue("Expected Error when read throws, got $result", result is KitchenResult.Error)
    }
}
