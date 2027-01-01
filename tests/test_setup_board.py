"""The one-click setup program, against a pretend board on the other end of the cable."""
import queue

import pytest

import setup_board as sb
from protocol import WIFI, encode_frame, encode_wifi


class FakeLink:
    def __init__(self, *replies):
        self.lines, self.alive, self.sent, self.replies = queue.Queue(), True, [], replies

    def write(self, data):
        self.sent.append(data)
        for r in self.replies:
            self.lines.put(r)


def test_wifi_frame_layout():
    assert encode_wifi("Home", "secret12") == encode_frame(WIFI, b"Home\0secret12")


def test_wifi_success_ignores_lines_about_the_old_network():
    link = FakeLink("WIFI connected Old http://10.0.0.9", "WIFI failed 15", "WIFI failed 15", "WIFI saved",
                    "MIC ok level 40 heap 1", "WIFI failed 8", "WIFI connected My Home 5 http://192.168.1.23")
    assert sb.send_wifi(link, "My Home 5", "secret12", 2) == "192.168.1.23"


@pytest.mark.parametrize("replies, words", [
    (["WIFI saved", "WIFI failed 15", "WIFI failed 15"], "password looks wrong"),
    (["WIFI saved", "WIFI failed 201"], "cannot see"),
    (["WIFI rejected"], "refused"),
    ([], "install Klarify first"),
])
def test_wifi_failures_say_what_to_do(replies, words):
    with pytest.raises(sb.SetupError, match=words):
        sb.send_wifi(FakeLink(*replies), "Home", "secret12", 0.6)


def test_ready_and_silent_board():
    assert sb.wait_ready(FakeLink("garbage", "PONG klarify-fw 2.1.1"), 2) == "2.1.1"
    with pytest.raises(sb.SetupError, match="does not answer"):
        sb.wait_ready(FakeLink(), 0.6)


def test_reads_the_laptops_wifi():
    text = "    Name : Wi-Fi\n    SSID                   : My Home\n    AP BSSID : aa\n    Band                   : {}\n    Channel                : {}\n"
    assert sb.current_wifi(text.format("5 GHz", 36)) == ("My Home", True)
    assert sb.current_wifi(text.format("2.4 GHz", 6)) == ("My Home", False)
    assert sb.current_wifi("There is no wireless interface") == ("", False)


def test_wifi_rules_match_the_firmware():
    assert sb.wifi_problem("Home", "") is None and sb.wifi_problem("Home", "secret12") is None
    assert sb.wifi_problem("", "secret12") and sb.wifi_problem("x" * 33, "") and sb.wifi_problem("Home", "short")


def test_mic_verdicts():
    assert "NOT FOUND" in sb.mic_verdict([(False, 0)] * 3)
    assert "nothing loud" in sb.mic_verdict([(True, 40), (True, 44)])
    assert "WORKS" in sb.mic_verdict([(True, 40), (True, 900)])


def test_waits_until_the_board_is_plugged_in():
    found = iter([None, None, "COM7"])
    assert sb.wait_for_port(lambda: next(found), lambda s: None) == "COM7"
