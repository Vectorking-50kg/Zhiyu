package funapp.ctrlcv.zhiyu.core.domain.model

enum class PersistentNotificationMode { AGGREGATED, INDIVIDUAL }

const val MAX_AGGREGATED_PROVIDERS = 4

fun canPinNotificationProvider(
    mode: PersistentNotificationMode,
    pinnedProviders: Collection<Platform>,
    candidate: Platform,
): Boolean = mode == PersistentNotificationMode.INDIVIDUAL || candidate in pinnedProviders ||
    pinnedProviders.distinct().size < MAX_AGGREGATED_PROVIDERS
