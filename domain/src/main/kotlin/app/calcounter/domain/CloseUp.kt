package app.calcounter.domain

/** A large lens can't focus on a pack that is held close. Zoomed in, people hold it further away, where it is sharp and still fills the picture. */
object CloseUp {
    private const val WIDTH_IN_VIEW_MM = 105.0
    private const val COMFORTABLE_DISTANCE_MM = 150.0
    private const val CLEARLY_IN_FOCUS = 1.2

    /** Phones change to a telephoto lens beyond this, which focuses even less closely. */
    private const val MOST = 2.0

    /**
     * @param nearestFocusDioptres 1 / metres, as Android gives it. Zero means that the lens has one fixed focus.
     * @param widthPerDistance how wide the view is, compared with how far away it is.
     */
    fun zoom(nearestFocusDioptres: Float?, widthPerDistance: Float?): Float {
        val nearestSharpMm = nearestFocusDioptres?.takeIf { it > 0 }?.let { 1000.0 / it * CLEARLY_IN_FOCUS } ?: 0.0
        val viewMm = maxOf(nearestSharpMm, COMFORTABLE_DISTANCE_MM) * (widthPerDistance ?: 1f)
        return (viewMm / WIDTH_IN_VIEW_MM).coerceIn(1.0, MOST).toFloat()
    }
}
