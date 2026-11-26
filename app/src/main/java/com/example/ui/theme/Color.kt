package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Porcelain, Deep Teal & Warm Peach Daylight Telemetry Palette
val BackgroundCanvas = Color(0xFFF6F8F9)     // Cool Alabaster
val SurfaceCard = Color(0xFFFFFFFF)          // Pure white elevated card
val SurfaceContainer = Color(0xFFEBF1F3)     // Soft mist slate for logs, segmented tracks & pills
val SurfaceContainerHigh = Color(0xFFE0E8EC) // Deeper mist slate
val HairlineBorder = Color(0xFFD8E2E6)       // 1dp hairline divider

val PrimaryTeal = Color(0xFF0B5E6B)          // Deep Ocean Teal (AAA primary contrast)
val SecondaryAzure = Color(0xFF146C94)       // Rich Cerulean-Azure (Hydrogen Ollama / streams)
val TealContainer = Color(0xFFD7EEF2)        // Soft ice-teal tint for active chips

val AccentPeach = Color(0xFFE07A5F)          // Warm Terracotta-Peach (Carbon / Leases / HITL)
val PeachContainer = Color(0xFFFCECE7)       // Soft warm peach wash for lease & warning cards

val TextPrimary = Color(0xFF0F1F24)          // Deep Pine-Charcoal
val TextSecondary = Color(0xFF475B63)        // Muted slate-pine
val TextTertiary = Color(0xFF6B7F87)         // Subtle telemetry caption ink

val VerifiedEmerald = Color(0xFF1B7F5C)      // BLAKE3 Proof-of-Work pass
val VerifiedEmeraldBg = Color(0xFFE4F5EE)

val VaultIndigo = Color(0xFF4A55A2)          // Tink API Wallet & Reflex Arcs
val VaultIndigoBg = Color(0xFFECEEF9)

val QuarantineCrimson = Color(0xFFC83E4D)    // Ring 0 isolation & hard-stop violations
val QuarantineCrimsonBg = Color(0xFFFDEBED)

// Semantic aliases aligned to the daylight telemetry system
val ObsidianBase = BackgroundCanvas
val ObsidianSurface = SurfaceCard
val SlateLayer1 = SurfaceCard
val SlateLayer2 = SurfaceContainer
val SlateLayer3 = SurfaceContainerHigh
val SolarAmber = AccentPeach
val SolarAmberMuted = PeachContainer
val PhosphorCyan = SecondaryAzure
val PhosphorCyanMuted = TealContainer
val LithiumViolet = VaultIndigo
val LithiumVioletMuted = VaultIndigoBg
val EmeraldVerified = VerifiedEmerald
val EmeraldMuted = VerifiedEmeraldBg
val CrimsonQuarantine = QuarantineCrimson
val CrimsonMuted = QuarantineCrimsonBg
