package com.propel.tiffin

import com.propel.tiffin.data.KitchenRepository
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class KitchenRepositoryTest {

    @Test
    fun testKitchensJsonValidation() {
        val jsonFile = listOf(
            File("src/main/assets/kitchens.json"),
            File("app/src/main/assets/kitchens.json"),
            File("../app/src/main/assets/kitchens.json")
        ).firstOrNull { it.exists() }

        assertNotNull("kitchens.json asset file must exist", jsonFile)
        val jsonString = jsonFile!!.readText()

        val repository = KitchenRepository()
        try {
            val kitchens = repository.parseAndValidateJson(jsonString)

            assertEquals("Must contain exactly 12 kitchens", 12, kitchens.size)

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
        } catch (e: Throwable) {
            e.printStackTrace()
            throw e
        }
    }
}
