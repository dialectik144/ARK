"""Pure-Python tests for the Android smoke scroll schedule."""
import unittest

from smoke_scroll import encode_input_text, scroll_direction, should_scroll, swipe_gesture, visible_content
import xml.etree.ElementTree as ET


class ScrollScheduleTest(unittest.TestCase):
    def test_initial_steps_reveal_content_below(self):
        self.assertEqual([should_scroll(i) for i in range(3)], [True, True, True])

    def test_first_sweep_reverses_to_reveal_content_above(self):
        # The sweep immediately after the initial down steps must reverse, not
        # continue producing the 12-swipe same-direction run seen in CI.
        directions = [should_scroll(i) for i in range(3, 11)]
        self.assertEqual(directions, [False] * 8)

    def test_alternates_sweeps_in_both_directions(self):
        directions = [should_scroll(i) for i in range(3, 35)]
        self.assertEqual(directions[0:8], [False] * 8)
        self.assertEqual(directions[8:16], [True] * 8)
        self.assertEqual(directions[16:24], [False] * 8)
        self.assertEqual(directions[24:32], [True] * 8)

    def test_no_same_direction_run_exceeds_sweep(self):
        directions = [should_scroll(i) for i in range(100)]
        longest = current = 1
        for previous, direction in zip(directions, directions[1:]):
            current = current + 1 if direction == previous else 1
            longest = max(longest, current)
        self.assertEqual(longest, 8)
        self.assertTrue(True in directions and False in directions)

    def test_custom_bounds(self):
        self.assertEqual([should_scroll(i, down_steps=2, sweep_steps=3) for i in range(8)],
                         [True, True, False, False, False, True, True, True])

    def test_swipe_gesture_stays_above_navigation_chrome(self):
        for up in (True, False):
            gesture = swipe_gesture(up)
            self.assertEqual(gesture[:2], ("input", "swipe"))
            y_start, y_end = int(gesture[3]), int(gesture[5])
            self.assertLess(y_start, 930)
            self.assertLess(y_end, 930)
            self.assertGreater(y_start, 100)
            self.assertGreater(y_end, 100)
            self.assertNotEqual(y_start, y_end)

    def test_encode_input_text_preserves_multi_word_strings(self):
        self.assertEqual(encode_input_text("Local outage"), "Local%soutage")
        self.assertEqual(encode_input_text("Mains power is out"), "Mains%spower%sis%sout")
        self.assertEqual(encode_input_text("12"), "12")

    def test_scroll_continues_until_visible_content_stops_changing(self):
        top = (("Top", "", "[0,100][100,150]"),)
        middle = (("Middle", "", "[0,100][100,150]"),)
        self.assertTrue(scroll_direction(top, middle, True))
        self.assertFalse(scroll_direction(middle, middle, True))
        self.assertTrue(scroll_direction(top, top, False))

    def test_scroll_snapshot_tracks_labels_and_position_not_unrelated_packages(self):
        root = ET.fromstring('''<hierarchy><node package="org.dialectik.ark" text="Region"
            content-desc="" bounds="[0,100][100,150]"/><node package="android"
            text="clock" bounds="[0,0][100,50]"/></hierarchy>''')
        self.assertEqual(visible_content(root, "org.dialectik.ark"),
                         (("Region", "", "[0,100][100,150]"),))


if __name__ == "__main__":
    unittest.main()
