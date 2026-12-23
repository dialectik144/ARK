"""Pure scroll-scheduling helpers shared by the Android smoke tools.

Kept dependency-free so the schedule can be unit tested without importing the
ADB-driven scripts (which read sys.argv at import time).
"""


def should_scroll(attempts, *, down_steps=3, sweep_steps=8):
    """Return the ``swipe(up=...)`` direction for a scroll attempt.

    ``True`` swipes the finger up (reveals content below the viewport);
    ``False`` swipes the finger down (reveals content above). Start with a few
    steps below the starting point, then immediately reverse and sweep back
    across and above the starting point, then alternate full sweeps so targets
    in either direction are covered regardless of the inherited scroll offset.
    """
    if attempts < down_steps:
        return True
    return ((attempts - down_steps) // sweep_steps) % 2 == 1


def swipe_gesture(up=True):
    """Return adb ``input swipe`` coordinates for the 720x1280 CI emulator.

    Stay inside the content area. Fixed status/emergency/navigation chrome
    begins around y=930 and intercepts gestures starting lower; the 600px drag
    advances roughly half a viewport while keeping overlap so no row is skipped.
    """
    if up:
        return ("input", "swipe", "360", "820", "360", "220", "700")
    return ("input", "swipe", "360", "220", "360", "820", "700")


def encode_input_text(value):
    """Encode a plain string for Android ``adb shell input text``.

    Android's ``input text`` treats bare spaces as shell argument separators
    and requires ``%s`` to type a space character.
    """
    return value.replace(" ", "%s")
