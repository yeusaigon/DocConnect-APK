package vn.connectopen.doc.data

/**
 * Smart multi-device form-factor classification distinguishing:
 * - Phone Portrait vs Phone Landscape (prevents wide phones from triggering Tablet 2-pane!)
 * - Foldable Book (vertical hinge) vs Foldable Tabletop (horizontal half-opened hinge)
 * - Tablet Portrait vs Tablet Landscape
 */
enum class DeviceLayoutMode {
    PHONE_PORTRAIT,
    PHONE_LANDSCAPE,
    FOLDABLE_BOOK,
    FOLDABLE_TABLETOP,
    TABLET_PORTRAIT,
    TABLET_LANDSCAPE;

    val isPhone: Boolean get() = this == PHONE_PORTRAIT || this == PHONE_LANDSCAPE
    val isTablet: Boolean get() = this == TABLET_PORTRAIT || this == TABLET_LANDSCAPE
    val isFoldable: Boolean get() = this == FOLDABLE_BOOK || this == FOLDABLE_TABLETOP
    val usesNavigationRail: Boolean get() = isTablet
    val usesDualPaneLibrary: Boolean get() = this == TABLET_LANDSCAPE || this == FOLDABLE_BOOK
    val usesTwoColumnGrid: Boolean get() = this == PHONE_LANDSCAPE || this == TABLET_PORTRAIT
}

data class HingeGeometry(
    val isPresent: Boolean = false,
    val isVertical: Boolean = false,
    val isHalfOpened: Boolean = false,
    val isSeparating: Boolean = false,
    val hingeSizeDp: Int = 0
)

object DevicePostureResolver {

    fun resolve(
        widthDp: Int,
        heightDp: Int,
        smallestWidthDp: Int,
        hinge: HingeGeometry = HingeGeometry()
    ): DeviceLayoutMode {
        val isLandscape = widthDp > heightDp

        // 1. Hardware Foldable posture takes priority when WindowManager reports a FoldingFeature
        if (hinge.isPresent) {
            if (!hinge.isVertical && hinge.isHalfOpened) {
                return DeviceLayoutMode.FOLDABLE_TABLETOP
            }
            if (hinge.isVertical && (hinge.isSeparating || widthDp >= 560)) {
                return DeviceLayoutMode.FOLDABLE_BOOK
            }
        }

        // 2. True Tablet check requires smallestScreenWidthDp >= 600dp (never false-triggers on wide phones!)
        if (smallestWidthDp >= 600) {
            return if (isLandscape && widthDp >= 820 && heightDp >= 520) {
                DeviceLayoutMode.TABLET_LANDSCAPE
            } else {
                DeviceLayoutMode.TABLET_PORTRAIT
            }
        }

        // 3. Phone (Portrait vs Landscape)
        return if (isLandscape) {
            DeviceLayoutMode.PHONE_LANDSCAPE
        } else {
            DeviceLayoutMode.PHONE_PORTRAIT
        }
    }
}
