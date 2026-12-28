package com.propel.tiffin.data

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

interface KitchenDataSource {
    suspend fun loadKitchens(): KitchenResult
}

class KitchenRepository(
    private val context: Context? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val jsonProvider: (() -> String)? = null
) : KitchenDataSource {

    override suspend fun loadKitchens(): KitchenResult = withContext(dispatcher) {
        try {
            val jsonString = when {
                jsonProvider != null -> jsonProvider.invoke()
                context != null -> context.assets.open("kitchens.json").bufferedReader().use { it.readText() }
                else -> return@withContext KitchenResult.Error("Context unavailable")
            }
            val kitchens = parseAndValidateJson(jsonString)

            if (kitchens.isEmpty()) {
                KitchenResult.Empty
            } else {
                KitchenResult.Success(kitchens)
            }
        } catch (e: Exception) {
            KitchenResult.Error("Failed to load kitchens: ${e.localizedMessage ?: e.message ?: "Unknown error"}", e)
        }
    }

    /**
     * Parses and validates a JSON array of kitchens.
     * - Returns an empty list for a syntactically valid empty array ("[]").
     * - Throws for malformed JSON, invalid kitchen records, or duplicate kitchen IDs.
     */
    fun parseAndValidateJson(jsonString: String): List<Kitchen> {
        val jsonArray = JSONArray(jsonString)
        val list = mutableListOf<Kitchen>()
        val seenIds = mutableSetOf<String>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val kitchen = parseKitchenObject(obj)

            if (!seenIds.add(kitchen.id)) {
                throw IllegalArgumentException("Duplicate kitchen ID found: ${kitchen.id}")
            }
            list.add(kitchen)
        }

        return list
    }

    private fun parseKitchenObject(obj: JSONObject): Kitchen {
        val id = obj.getString("id")
        val name = obj.getString("name")
        val cuisine = obj.getString("cuisine")
        val pricePerTiffin = obj.getDouble("pricePerTiffin")
        val foodTypeStr = obj.getString("foodType")
        val foodType = try {
            FoodType.valueOf(foodTypeStr)
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid foodType '$foodTypeStr' for kitchen ID '$id'")
        }
        val rating = obj.getDouble("rating")

        val windowsArray = obj.getJSONArray("sampleDeliveryWindows")
        val deliveryWindows = mutableListOf<String>()
        for (j in 0 until windowsArray.length()) {
            deliveryWindows.add(windowsArray.getString(j))
        }

        val menuArray = obj.getJSONArray("weeklyMenu")
        val weeklyMenu = mutableListOf<MenuItem>()
        for (k in 0 until menuArray.length()) {
            val itemObj = menuArray.getJSONObject(k)
            weeklyMenu.add(
                MenuItem(
                    day = itemObj.getString("day"),
                    mainDish = itemObj.getString("mainDish"),
                    sideDish = itemObj.getString("sideDish"),
                    breadOrRice = itemObj.getString("breadOrRice"),
                    accompaniment = itemObj.getString("accompaniment")
                )
            )
        }

        return Kitchen(
            id = id,
            name = name,
            cuisine = cuisine,
            pricePerTiffin = pricePerTiffin,
            foodType = foodType,
            rating = rating,
            sampleDeliveryWindows = deliveryWindows,
            weeklyMenu = weeklyMenu
        )
    }
}
