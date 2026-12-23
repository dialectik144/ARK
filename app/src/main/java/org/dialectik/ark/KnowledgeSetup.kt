package org.dialectik.ark

/**
 * Pure guided-setup presentation for relevant knowledge.
 *
 * Roles separate the one in-app offline path (foundational Kiwix/ZIM
 * downloads and imports) from region-relevant official sources and from
 * optional specialist/other-region sources. Grouping preserves the
 * caller's existing catalogue ordering within each role and never hides
 * a source: the union of the groups is exactly the input list.
 *
 * States are derived only from the inputs supplied here: a source is
 * installed/ready only when the caller supplies a count of actually
 * registered, ready packs for it, and a completed transfer is reported
 * as downloaded-not-added — never as verified, installed or readable.
 * Online-only sources can never become installed through this logic.
 * The catalogue carries no structured licence or size field, so both
 * are reported as Unknown rather than invented.
 */
enum class KnowledgeSetupRole(val label: String, val stepHeading: String) {
    FOUNDATIONAL("Foundational", "Step 1 · Start here: foundational offline knowledge"),
    REGIONAL("Region-relevant", "Step 2 · Relevant to your region"),
    SPECIALIST("Specialist / other region", "Step 3 · Specialist and other-region sources (optional)")
}

enum class KnowledgeSetupStateKind(val chipLabel: String) {
    INSTALLED_READY("Installed · ready offline"),
    READY_TO_ADD("Downloaded · not yet added"),
    DOWNLOADING("Downloading · not yet added"),
    UNAVAILABLE("Unavailable · not installed"),
    RECOMMENDED("Recommended · not installed"),
    OPTIONAL("Optional · not installed")
}

/** Live Kiwix transfer state for the in-app source, before any verification/add step. */
enum class KnowledgePendingState { NONE, ACTIVE, COMPLETE_NOT_ADDED, FAILED }

data class KnowledgeSetupPresentation(
    val source: KnowledgeSource,
    val role: KnowledgeSetupRole,
    val state: KnowledgeSetupStateKind,
    val reason: String,
    val accessLabel: String,
    val formatLabel: String,
    val sizeLabel: String,
    val licenceLabel: String,
    val providerLabel: String,
    val catalogueRole: KnowledgeCatalogueRole = source.catalogueRole,
    val languageLabel: String = KnowledgeSetupRules.UNKNOWN,
    val checksumLabel: String = KnowledgeSetupRules.UNKNOWN,
    val setupPurpose: String = ""
) {
    val isInstalledReady: Boolean get() = state == KnowledgeSetupStateKind.INSTALLED_READY
}

object KnowledgeSetupRules {

    /** The catalogue has no per-source size field; unknown is labelled unknown. */
    const val UNKNOWN = "Unknown"

    /**
     * In-app downloadable sources are foundational wherever they apply.
     * Sources explicitly marked OPTIONAL or ONLINE_ONLY (such as time-sensitive
     * recall portals) remain optional in Step 3 even when they match the
     * configured region, rather than becoming default regional survival
     * recommendations. Other non-Global sources relevant to the configured
     * profile region are region-relevant; everything else stays optional
     * specialist breadth. Global sources remain visible for every region.
     */
    fun roleFor(source: KnowledgeSource, configuredRegion: String): KnowledgeSetupRole = when {
        source.access == KnowledgeAccess.IN_APP -> KnowledgeSetupRole.FOUNDATIONAL
        source.catalogueRole == KnowledgeCatalogueRole.OPTIONAL ||
            source.catalogueRole == KnowledgeCatalogueRole.ONLINE_ONLY -> KnowledgeSetupRole.SPECIALIST
        source.region != "Global" && KnowledgeCatalog.regionApplies(source.region, configuredRegion) ->
            KnowledgeSetupRole.REGIONAL
        else -> KnowledgeSetupRole.SPECIALIST
    }

    /** Partitions [sources] by role in step order, preserving input order within each role. */
    fun group(sources: List<KnowledgeSource>, configuredRegion: String): Map<KnowledgeSetupRole, List<KnowledgeSource>> =
        KnowledgeSetupRole.entries.associateWith { role ->
            sources.filter { roleFor(it, configuredRegion) == role }
        }

    /** Strongest pending state wins: a finished transfer outranks an active one, which outranks a failure. */
    fun pendingState(states: List<KnowledgePendingState>): KnowledgePendingState = when {
        KnowledgePendingState.COMPLETE_NOT_ADDED in states -> KnowledgePendingState.COMPLETE_NOT_ADDED
        KnowledgePendingState.ACTIVE in states -> KnowledgePendingState.ACTIVE
        KnowledgePendingState.FAILED in states -> KnowledgePendingState.FAILED
        else -> KnowledgePendingState.NONE
    }

    fun presentation(
        source: KnowledgeSource,
        configuredRegion: String,
        readyKiwixPackCount: Int = 0,
        pending: KnowledgePendingState = KnowledgePendingState.NONE
    ): KnowledgeSetupPresentation {
        val role = roleFor(source, configuredRegion)
        val providerKnown = isKnownProviderUrl(source.url)
        val accessLabel = when (source.access) {
            KnowledgeAccess.IN_APP -> "Offline download in ARK (ZIM)"
            KnowledgeAccess.ONLINE -> "Online only · not installed"
            KnowledgeAccess.MANUAL -> "Manual import · not installed unless added"
        }
        val state: KnowledgeSetupStateKind
        val reason: String
        when {
            source.access == KnowledgeAccess.IN_APP && readyKiwixPackCount > 0 -> {
                state = KnowledgeSetupStateKind.INSTALLED_READY
                reason = "A Kiwix collection is registered and ready on this device" +
                    if (readyKiwixPackCount == 1) "." else " ($readyKiwixPackCount packs)."
            }
            source.access == KnowledgeAccess.IN_APP && pending == KnowledgePendingState.COMPLETE_NOT_ADDED -> {
                state = KnowledgeSetupStateKind.READY_TO_ADD
                reason = "The download finished transferring, but it is not yet checked against publisher metadata " +
                    "(where available) or added to the library, so it is not installed or readable yet."
            }
            source.access == KnowledgeAccess.IN_APP && pending == KnowledgePendingState.ACTIVE -> {
                state = KnowledgeSetupStateKind.DOWNLOADING
                reason = "A download is in progress. It will not be installed or readable until the transfer finishes " +
                    "and you verify (where publisher metadata exists) and add it to the library."
            }
            source.access == KnowledgeAccess.IN_APP && pending == KnowledgePendingState.FAILED -> {
                state = KnowledgeSetupStateKind.UNAVAILABLE
                reason = "The last download failed or its record is unavailable, so nothing was added. " +
                    "Retry the download or browse alternatives in the full directory."
            }
            !providerKnown -> {
                state = KnowledgeSetupStateKind.UNAVAILABLE
                reason = "No usable provider link is known for this source in the catalogue, so it cannot be opened from ARK yet."
            }
            role == KnowledgeSetupRole.FOUNDATIONAL -> {
                state = KnowledgeSetupStateKind.RECOMMENDED
                reason = "Start here: add a general offline collection — for example Wikipedia or another Kiwix collection — " +
                    "or import a ZIM file. Only a pack added to the library counts as installed."
            }
            role == KnowledgeSetupRole.REGIONAL && source.access == KnowledgeAccess.MANUAL -> {
                state = KnowledgeSetupStateKind.RECOMMENDED
                reason = "Relevant to your configured region ($configuredRegion). Import is manual: no copy is " +
                    "registered in ARK unless you obtain a supported file and add it."
            }
            role == KnowledgeSetupRole.REGIONAL -> {
                state = KnowledgeSetupStateKind.RECOMMENDED
                reason = "Relevant to your configured region ($configuredRegion). This opens the official online source; " +
                    "opening it does not add it to ARK or make it available offline."
            }
            source.access == KnowledgeAccess.MANUAL -> {
                state = KnowledgeSetupStateKind.OPTIONAL
                reason = "Optional additional source. Import is manual: no copy is registered in ARK unless you " +
                    "obtain a supported file and add it."
            }
            else -> {
                state = KnowledgeSetupStateKind.OPTIONAL
                reason = "Optional additional source. It opens online only and is not installed in ARK. " +
                    "Global and other-region sources stay listed here and in the full directory."
            }
        }
        return KnowledgeSetupPresentation(
            source = source,
            role = role,
            state = state,
            reason = reason,
            accessLabel = accessLabel,
            formatLabel = source.formatNote.takeIf { it.isNotBlank() } ?: UNKNOWN,
            sizeLabel = UNKNOWN,
            licenceLabel = source.licenceStatus.trim().ifBlank { UNKNOWN },
            providerLabel = if (providerKnown) source.url.trim() else UNKNOWN,
            catalogueRole = source.catalogueRole,
            languageLabel = source.language.trim().ifBlank { UNKNOWN },
            checksumLabel = source.checksumStatus.trim().ifBlank { UNKNOWN },
            setupPurpose = source.setupPurpose.trim()
        )
    }

    private fun isKnownProviderUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("https://") && clean.length > "https://".length && clean.none { it.isWhitespace() }
    }
}
