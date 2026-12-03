package funapp.ctrlcv.zhiyu.core.domain.model

import org.junit.Assert.*
import org.junit.Test

class PersistentNotificationModeTest {
    private val four = Platform.displayOrder.take(4)

    @Test fun aggregateAcceptsFourthProviderButRejectsFifth() {
        assertTrue(canPinNotificationProvider(PersistentNotificationMode.AGGREGATED, four.take(3), four.last()))
        assertFalse(canPinNotificationProvider(PersistentNotificationMode.AGGREGATED, four, Platform.DEVIN))
    }

    @Test fun editingAnExistingProviderOrPinningAnotherOfItsAccountsDoesNotCountItTwice() {
        assertTrue(canPinNotificationProvider(PersistentNotificationMode.AGGREGATED, four + four, four.first()))
        assertTrue(canPinNotificationProvider(PersistentNotificationMode.AGGREGATED, List(8) { four.first() }, four.last()))
    }

    @Test fun individualNotificationsAllowAllProviders() {
        Platform.displayOrder.forEach {
            assertTrue(canPinNotificationProvider(PersistentNotificationMode.INDIVIDUAL, Platform.displayOrder, it))
        }
    }
}
