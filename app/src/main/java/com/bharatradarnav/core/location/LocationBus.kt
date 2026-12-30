package com.bharatradarnav.core.location

import com.bharatradarnav.core.model.LocationFix
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object LocationBus {
    private val mutableLocation = MutableStateFlow<LocationFix?>(null)
    private val mutableTracking = MutableStateFlow(false)

    val location: StateFlow<LocationFix?> = mutableLocation.asStateFlow()
    val isTracking: StateFlow<Boolean> = mutableTracking.asStateFlow()

    fun publish(fix: LocationFix) {
        mutableLocation.value = fix
    }

    fun setTracking(value: Boolean) {
        mutableTracking.value = value
    }

    fun clear() {
        mutableLocation.value = null
        mutableTracking.value = false
    }
}
