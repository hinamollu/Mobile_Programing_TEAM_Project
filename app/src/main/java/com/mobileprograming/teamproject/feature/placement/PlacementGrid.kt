package com.mobileprograming.teamproject.feature.placement

import kotlin.math.roundToInt

data class PointMm(val x: Int, val y: Int)

data class GridPoint(val column: Double, val row: Double)

/** Origin at the room's top left, with x/column rightward and y/row downward. */
class PlacementGrid(val cellSizeMm: Int) {
    init {
        require(cellSizeMm > 0)
    }

    /** Keeps fractional cells so that existing dimensions and positions retain their precision. */
    fun toGrid(point: PointMm): GridPoint = GridPoint(
        column = toGrid(point.x.toDouble()),
        row = toGrid(point.y.toDouble()),
    )

    fun toMillimeters(point: GridPoint): PointMm = PointMm(
        x = toMillimeters(point.column),
        y = toMillimeters(point.row),
    )

    fun toGrid(millimeters: Double): Double = millimeters / cellSizeMm

    fun toMillimeters(cells: Double): Int = roundMillimeters(cells * cellSizeMm)

    companion object {
        /** Converts the Android catalog's meter values to the engine's millimeters. */
        fun metersToMillimeters(meters: Double): Int = roundMillimeters(meters * 1_000)

        fun millimetersToMeters(millimeters: Int): Double = millimeters / 1_000.0

        private fun roundMillimeters(value: Double): Int {
            require(value.isFinite())
            // Check the rounded range, including sub-millimeter floating-point error at either end.
            require(value >= Int.MIN_VALUE - 0.5 && value < Int.MAX_VALUE + 0.5)
            return value.roundToInt()
        }
    }
}
