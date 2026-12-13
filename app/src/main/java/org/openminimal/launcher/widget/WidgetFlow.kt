package org.openminimal.launcher.widget

/** Decisions of the add/reconfigure flow, kept pure so each rule is unit-tested without Android. */
object WidgetFlow {
    /** How the configure step of an add flow behaves. */
    enum class ConfigPlan {
        /** No configuration activity, or the provider says its default configuration is enough. */
        SKIP,

        /** The activity must finish with RESULT_OK; cancelling discards the widget. */
        REQUIRED,

        /** The activity is offered, but cancelling keeps the widget with its default configuration. */
        OPTIONAL,
    }

    /**
     * `configuration_optional` and `reconfigurable` only exist on API 31+. With both set the host skips
     * the activity entirely and the user can reconfigure later. With only `configuration_optional` the
     * activity is still offered, but cancelling is not an error. Anything else requires configuration.
     */
    fun configPlan(provider: WidgetProviderSnapshot, sdkInt: Int): ConfigPlan = when {
        !provider.hasConfigure -> ConfigPlan.SKIP
        sdkInt >= WidgetSizing.API_TARGET_CELLS && provider.configurationOptional && provider.reconfigurable ->
            ConfigPlan.SKIP
        sdkInt >= WidgetSizing.API_TARGET_CELLS && provider.configurationOptional -> ConfigPlan.OPTIONAL
        else -> ConfigPlan.REQUIRED
    }

    /** The reconfigure action is only offered when the provider declares support for it. */
    fun canReconfigure(provider: WidgetProviderSnapshot, sdkInt: Int): Boolean =
        provider.hasConfigure && sdkInt >= WidgetSizing.API_TARGET_CELLS && provider.reconfigurable

    /** Where a pending flow ended up when the activity result arrived. */
    enum class Outcome {
        /** Add the widget to the grid. */
        PLACE,

        /** Throw away the id this flow allocated. */
        DISCARD,

        /** Leave the existing widget untouched. */
        KEEP_EXISTING,
    }

    fun onConfigureResult(pending: PendingWidget, resultOk: Boolean): Outcome = when (pending.operation) {
        WidgetOperation.RECONFIGURE -> Outcome.KEEP_EXISTING
        WidgetOperation.ADD -> if (resultOk || pending.keepOnConfigureCancel) Outcome.PLACE else Outcome.DISCARD
    }

    /**
     * What to do with a pending flow found at launch with no system UI waiting on it. No result will
     * ever arrive for it. A bound configure flow is conservatively kept: a successful result may have
     * arrived just before a failed placement write or process death. Only an explicit configure
     * cancellation may discard it; absence of a result is not proof of cancellation.
     */
    fun onStale(pending: PendingWidget): Outcome = when {
        pending.operation == WidgetOperation.RECONFIGURE -> Outcome.KEEP_EXISTING
        pending.stage == WidgetStage.CONFIGURE || pending.stage == WidgetStage.PIN_ACCEPTED -> Outcome.PLACE
        else -> Outcome.DISCARD
    }
}

/** Compares persisted records with what the host actually holds. */
object WidgetReconciler {
    data class Plan(
        /** Placements whose id the host no longer has: the system removed them (provider uninstalled, restore). */
        val dropPlacements: Set<Int>,
        /** Ids the host holds for this launcher that nothing references: leaked by a crash mid-allocation. */
        val orphans: Set<Int>,
    )

    /**
     * [hostIds] must be the ids of this launcher's own host only. Orphans are reported only for an
     * initialized store: a wiped or unreadable store looks empty, and deleting every widget because
     * the bookkeeping vanished would destroy data that could still be recovered.
     */
    fun plan(snapshot: WidgetStoreSnapshot, hostIds: Set<Int>): Plan {
        // Launcher-drawn widgets own no host id, so the host can neither confirm nor orphan them.
        val placed = snapshot.placements.map { it.appWidgetId }.filterNot(InternalWidget::isInternalId).toSet()
        val known = placed + snapshot.doomed + listOfNotNull(snapshot.pending?.appWidgetId)
        return Plan(
            dropPlacements = placed - hostIds,
            orphans = if (snapshot.initialized) hostIds - known else emptySet(),
        )
    }
}
