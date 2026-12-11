package com.nikarmo.autoweather.car

import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Header
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.PaneTemplate

/**
 * Applies a unified [Header] on Car API 7+ hosts (replacing deprecated setTitle / setHeaderAction /
 * setActionStrip methods in androidx.car.app 1.7.0) while preserving backwards compatibility with
 * older Android Auto head units running Car API < 7.
 */
internal fun ListTemplate.Builder.applyHeaderCompat(
    carContext: CarContext,
    title: CharSequence,
    startAction: Action,
    endActions: List<Action> = emptyList(),
): ListTemplate.Builder {
    if (carContext.carAppApiLevel >= 7) {
        val headerBuilder = Header.Builder()
            .setTitle(title)
            .setStartHeaderAction(startAction)
        for (action in endActions.take(2)) {
            headerBuilder.addEndHeaderAction(action)
        }
        setHeader(headerBuilder.build())
    } else {
        applyLegacyListHeader(title, startAction, endActions)
    }
    return this
}

@Suppress("DEPRECATION")
private fun ListTemplate.Builder.applyLegacyListHeader(
    title: CharSequence,
    startAction: Action,
    endActions: List<Action>,
) {
    setTitle(title)
    setHeaderAction(startAction)
    if (endActions.isNotEmpty()) {
        val stripBuilder = ActionStrip.Builder()
        for (action in endActions) {
            stripBuilder.addAction(action)
        }
        setActionStrip(stripBuilder.build())
    }
}

internal fun MessageTemplate.Builder.applyHeaderCompat(
    carContext: CarContext,
    title: CharSequence,
    startAction: Action,
): MessageTemplate.Builder {
    if (carContext.carAppApiLevel >= 7) {
        val header = Header.Builder()
            .setTitle(title)
            .setStartHeaderAction(startAction)
            .build()
        setHeader(header)
    } else {
        applyLegacyMessageHeader(title, startAction)
    }
    return this
}

@Suppress("DEPRECATION")
private fun MessageTemplate.Builder.applyLegacyMessageHeader(
    title: CharSequence,
    startAction: Action,
) {
    setTitle(title)
    setHeaderAction(startAction)
}

internal fun PaneTemplate.Builder.applyHeaderCompat(
    carContext: CarContext,
    title: CharSequence,
    startAction: Action,
    endActions: List<Action> = emptyList(),
): PaneTemplate.Builder {
    if (carContext.carAppApiLevel >= 7) {
        val headerBuilder = Header.Builder()
            .setTitle(title)
            .setStartHeaderAction(startAction)
        for (action in endActions.take(2)) {
            headerBuilder.addEndHeaderAction(action)
        }
        setHeader(headerBuilder.build())
    } else {
        applyLegacyPaneHeader(title, startAction, endActions)
    }
    return this
}

@Suppress("DEPRECATION")
private fun PaneTemplate.Builder.applyLegacyPaneHeader(
    title: CharSequence,
    startAction: Action,
    endActions: List<Action>,
) {
    setTitle(title)
    setHeaderAction(startAction)
    if (endActions.isNotEmpty()) {
        val stripBuilder = ActionStrip.Builder()
        for (action in endActions) {
            stripBuilder.addAction(action)
        }
        setActionStrip(stripBuilder.build())
    }
}
