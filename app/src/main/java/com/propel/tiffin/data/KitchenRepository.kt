package com.propel.tiffin.data

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class KitchenRepository(
    private val context: Context? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun loadKitchens(): KitchenResult = withContext(dispatcher) {
        try {
            val ctx = context ?: return@withContext KitchenResult.Error("Context unavailable")
            val jsonString = ctx.assets.open("kitchens.json").bufferedReader().use { it.readText() }
            val kitchens = parseAndValidateJson(jsonString)

            if (kitchens.isEmpty()) {
                KitchenResult.Error("No kitchens available in the catalog.")
            } else {
                KitchenResult.Success(kitchens)
            }
        } catch (e: Exception) {
            KitchenResult.Error("Failed to load kitchens: ${e.localizedMessage}", e)
        }
    }

    fun parseAndValidateJson(jsonString: String): List<Kitchen> {
        val jsonArray = JSONArray(jsonString)
        if (jsonArray.length() != 12) {
            throw IllegalArgumentException("Expected exactly 12 kitchens, but found ${jsonArray.length()}")
        }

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
