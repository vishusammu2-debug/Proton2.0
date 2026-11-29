package com.example.domain.model

enum class NeuralCoreState(val label: String) {
    IDLE("IDLE // READY"),
    LISTENING("LISTENING // MIC ACTIVE"),
    THINKING("THINKING // NEURAL SYNC"),
    SPEAKING("SPEAKING // VOICE OUT"),
    SLEEP("SLEEP // STANDBY"),
    ERROR("ERROR // ATTENTION")
}
