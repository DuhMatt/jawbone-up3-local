import struct
import unittest

from up3_tool import protocol as p


class ProtocolTests(unittest.TestCase):
    def test_protocol_version(self):
        raw = bytes.fromhex("6F1F00002000")
        expected = dict(protocol_id=8047, major=0, minor=32, matches_sparta_429=True, extra_hex="")
        self.assertEqual(p.decode_protocol_version(raw), expected)
        self.assertEqual(p.decode_payload(0, raw), dict(opcode=0, name="ProtocolVersion", **expected))
        self.assertFalse(p.decode_protocol_version(bytes.fromhex("6F1F00001F00"))["matches_sparta_429"])
        with self.assertRaises(ValueError):
            p.decode_protocol_version(raw[:-1])

    def test_up3_protocol_version(self):
        payload = bytes.fromhex("6f1f00002906010100")
        self.assertEqual(p.decode_protocol_version(payload), dict(
            protocol_id=8047, major=0, minor=1577, matches_sparta_429=True, extra_hex="010100"))

    def test_control_datetime(self):
        self.assertTrue(p.decode_control_datetime(bytes(12))["is_unset"])
        data = struct.pack("<BBBBBBhi", 17, 22, 15, 12, 24, 0, 2026, 28800)
        self.assertEqual(p.decode_control_datetime(data), dict(
            hour=17, minute=22, second=15, month=12, day=24, pad=0,
            year=2026, tz_offset_sec=28800, is_unset=False))

    def test_up2_battery(self):
        self.assertEqual(p.decode_battery_reading(bytes.fromhex("00086B0E")),
                         dict(d_byte=0, e_byte=8, voltage_mv=3691))

    def test_up2_epoch(self):
        data = bytes.fromhex("0100590000000BBBA35500000000")
        entry = dict(field_d=89, field_e=1436793611, field_f=0)
        self.assertEqual(p.decode_epoch_response(data), dict(count=1, entries=[entry]))
        self.assertEqual(p.decode_epoch_response(bytes(2)), dict(count=0, entries=[]))

    def test_heart_rate(self):
        data = bytes.fromhex("0148785634F2")
        self.assertEqual(p.decode_heart_rate_response(data), dict(
            status_byte=1, valid=True, bpm=72, timestamp=0xF2345678))
        self.assertFalse(p.decode_heart_rate_response(bytes(6))["valid"])
        self.assertEqual(p.decode_heart_rate_notification(bytes.fromhex("01020304785634F2")),
                         dict(d=1, e=2, f=3, m=4, timestamp=0xF2345678))

    def test_activity(self):
        raw = (1 | 511 << 7 | 700 << 16 | 42 << 26 | 19 << 32 | 8 << 37
               | 5 << 42 | 6 << 45 | 210 << 48)
        self.assertEqual(p.decode_tick_data(raw), dict(
            i=1, j=0, data_type=0, a=511, b=700, c=42, d=19, e=8,
            sleep_stage0=5, sleep_stage1=6, h=210, activity_avg=13.5))

    def test_user_event(self):
        self.assertEqual(p.decode_tick_data(0x586), dict(i=0, j=1, data_type=1, event_type=5))

    def test_gsr_temp(self):
        raw = (11 | 8191 << 7 | 254 << 20 | 3 << 28 | 4 << 36 | 5 << 44 | 6 << 52 | 9 << 56)
        self.assertEqual(p.decode_tick_data(raw), dict(
            i=1, j=1, data_type=2, a=8191, b=254, c=3, d=4, e=5, f=6, g=9))

    def test_dispatch(self):
        for op, name, size, key in [
            (0x84, "BatteryReading", 4, "voltage_mv"), (0x32, "EpochResponse", 2, "entries"),
            (0x35, "Epoch", 2, "entries"), (0xC4, "HeartRate", 6, "bpm"),
            (0xA1, "HeartRateNotification", 8, "timestamp"),
        ]:
            result = p.decode_payload(op, bytes(size))
            self.assertEqual((result["opcode"], result["name"]), (op, name))
            self.assertIn(key, result)
            for length in (size - 1, size + 1):
                with self.assertRaises(ValueError):
                    p.decode_payload(op, bytes(length))
        for op, name in [(0x31, "TickResponse"), (0xFF, "Unknown")]:
            self.assertEqual(p.decode_payload(op, b"\xab"), dict(opcode=op, name=name, raw_hex="ab"))

    def test_invalid(self):
        with self.assertRaises(ValueError):
            p.decode_control_datetime(bytes(11))
        with self.assertRaises(ValueError):
            p.decode_epoch_response(b"\x01\x00")
        with self.assertRaises(ValueError):
            p.decode_payload(256, b"")
        for value in (-1, 1 << 64):
            with self.assertRaises(ValueError):
                p.decode_tick_data(value)
