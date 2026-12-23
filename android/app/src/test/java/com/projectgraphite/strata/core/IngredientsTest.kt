package com.projectgraphite.strata.core

import org.junit.Assert.assertEquals
import org.junit.Test

class IngredientsTest {
    @Test
    fun `amounts at the start of a line follow the servings`() {
        assertEquals("4 cups rice", scaled("2 cups rice", 2.0))
        assertEquals("300 g flour", scaled("200 g flour", 1.5))
        assertEquals("200g butter", scaled("100g butter", 2.0))
        assertEquals("0.8 kg potatoes", scaled("0.4 kg potatoes", 2.0))
        assertEquals("12.5 ml vanilla", scaled("25 ml vanilla", .5))
    }

    @Test
    fun `fractions are read and written the way recipes write them`() {
        assertEquals("1 tsp salt", scaled("1/2 tsp salt", 2.0))
        assertEquals("3 cups milk", scaled("1 1/2 cups milk", 2.0))
        assertEquals("¾ cup oil", scaled("1½ cup oil", .5))
        assertEquals("⅓ cup sugar", scaled("1 cup sugar", 1 / 3.0))
        assertEquals("2 onions", scaled("4 onions", .5))
    }

    @Test
    fun `both ends of a range change`() = assertEquals("4-6 cloves garlic", scaled("2-3 cloves garlic", 2.0))

    @Test
    fun `lines without a leading amount stay as they are`() {
        assertEquals("Salt to taste", scaled("Salt to taste", 3.0))
        assertEquals("Flour, type 00", scaled("Flour, type 00", 3.0))
        assertEquals("70% dark chocolate", scaled("70% dark chocolate", 2.0))
        assertEquals("2 (400 g) cans tomatoes", scaled("1 (400 g) cans tomatoes", 2.0))
        assertEquals("1 egg", scaled("1 egg", 1.0))
    }
}
