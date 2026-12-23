package com.drcmind.cleaapp.domain.model

/** État de l'historique et de l'édition des cycles antérieurs (#32). */
data class CycleHistoryState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val cycles: List<MenstrualCycle> = emptyList(),
    val error: String? = null,
    val selectedCycle: MenstrualCycle? = null,
    val isDetailLoading: Boolean = false,
    val actionError: String? = null,
    val actionMessage: String? = null
)
