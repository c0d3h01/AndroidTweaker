package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.AccessMode
import kotlinx.serialization.Serializable

/** The confirmed profile plus who applied it; boot reapply needs a root-confirmed apply. */
@Serializable
data class ProfileSelection(
  val code: Int = -1,
  val access: String? = null,
  val reapplyOnBoot: Boolean = false,
  val bootApplyPending: Boolean = false,
  /** What the last apply of [profile] used, and in which boot. Null after an update from an older version. */
  val applied: ProfileSettings? = null,
  val appliedBoot: Int? = null,
) {
  val profile: Profile? get() = Profile.fromCode(code)
  val accessMode: AccessMode? get() = AccessMode.fromName(access)

  fun canReapply(code: Int): Boolean =
    code != -1 && reapplyOnBoot && !bootApplyPending && accessMode == AccessMode.ROOT && profile?.code == code

  fun confirmed(profile: Profile, mode: AccessMode): ProfileSelection = copy(code = profile.code, access = mode.name, bootApplyPending = false)

  /** Whether [profile] with its current [settings] is what the phone runs in this [boot]. */
  fun statusOf(profile: Profile, settings: ProfileSettings, boot: Int): ProfileStatus = when {
    profile != this.profile -> ProfileStatus.OFF
    appliedBoot != null && appliedBoot != boot -> ProfileStatus.CLEARED
    applied != null && applied.sanitized() != settings.sanitized() -> ProfileStatus.EDITED
    else -> ProfileStatus.ACTIVE
  }
}

/** [EDITED]: its settings changed since the last apply. [CLEARED]: a restart undid it. */
enum class ProfileStatus { OFF, ACTIVE, EDITED, CLEARED }
