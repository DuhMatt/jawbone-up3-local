"""Offline Sparta decoders. Stream payloads exclude the four-byte BtleLink header."""
import struct


OPCODES: dict[int, str] = {
    0x00: "ProtocolVersion",
    0x01: "SetConnectionSpeed",
    0x02: "SpeedChangeComplete",
    0x03: "KeyExchangeRequest",
    0x04: "AuthenticateRequest",
    0x05: "Challenge",
    0x06: "SecureChannelRequest",
    0x31: "TickResponse",
    0x32: "EpochResponse",
    0x34: "Replay",
    0x35: "Epoch",
    0x36: "ActivitySummary",
    0x37: "RealTimeSummaryStateRequest",
    0x38: "RecordRateRequest",
    0x40: "AlertCommand/SyncVersionResponse",
    0x43: "SmartAlarmFiredResponse",
    0x46: "IdleAlertFiredResponse",
    0x48: "ReminderFiredResponse",
    0x71: "BeginWalkingNotification",
    0x72: "EndWalkingNotification",
    0x84: "BatteryReading",
    0x86: "GetStageFirmwareInfoResponse",
    0x87: "OtaProgressResponse",
    0xA1: "HeartRateNotification",
    0xC0: "SyncVersionResponse",
    0xC1: "SyncVersionResponse",
    0xC2: "SettingsSyncVersionResponse",
    0xC4: "HeartRate",
    0xC5: "NfcIdResponse",
    0xC6: "StartTimerResponse",
    0xC7: "StopTimerResponse",
    0xC8: "UserModeResponse",
    0xD1: "UserModeChangedResponse",
}


def _unpack(fmt: str, data: bytes) -> tuple:
    try:
        return struct.unpack(fmt, data)
    except struct.error as exc:
        raise ValueError(f"expected {struct.calcsize(fmt)} bytes, got {len(data)}") from exc


def decode_protocol_version(payload: bytes) -> dict:
    protocol_id, major, minor = _unpack("<HHH", payload[:6])
    return dict(protocol_id=protocol_id, major=major, minor=minor,
                matches_sparta_429=protocol_id == 8047 and major == 0 and minor >= 32,
                extra_hex=payload[6:].hex())


def decode_control_datetime(data: bytes) -> dict:
    hour, minute, second, month, day, pad, year, offset = _unpack("<BBBBBBhi", data)
    return dict(hour=hour, minute=minute, second=second, month=month, day=day,
                pad=pad, year=year, tz_offset_sec=offset, is_unset=not any(data))


def decode_battery_reading(payload: bytes) -> dict:
    d, e, mv = _unpack("<BBH", payload)
    return dict(d_byte=d, e_byte=e, voltage_mv=mv)


def decode_epoch_response(payload: bytes) -> dict:
    count, = _unpack("<H", payload[:2])
    if len(payload) != 2 + 12 * count:
        raise ValueError(f"expected {count} epoch entries, got {len(payload) - 2} bytes")
    entries = [dict(field_d=d, field_e=e, field_f=f)
               for d, e, f in struct.iter_unpack("<III", payload[2:])]
    return dict(count=count, entries=entries)


def decode_heart_rate_response(payload: bytes) -> dict:
    status, bpm, timestamp = _unpack("<BBI", payload)
    return dict(status_byte=status, valid=status == 1, bpm=bpm, timestamp=timestamp)


def decode_heart_rate_notification(payload: bytes) -> dict:
    d, e, f, m, timestamp = _unpack("<BBBBI", payload)
    return dict(d=d, e=e, f=f, m=m, timestamp=timestamp)


def _bits(val: int, msb: int, lsb: int) -> int:
    return (val >> lsb) & ((1 << (msb - lsb + 1)) - 1)


def decode_tick_data(raw_64bit: int) -> dict:
    v = raw_64bit
    if not 0 <= v < 1 << 64:
        raise ValueError("expected an unsigned 64-bit tick")
    kind = _bits(v, 6, 2)
    result = dict(i=v & 1, j=_bits(v, 1, 1), data_type=kind)
    if kind == 0:
        d, e = _bits(v, 36, 32), _bits(v, 41, 37)
        result.update(a=_bits(v, 15, 7), b=_bits(v, 25, 16), c=_bits(v, 31, 26),
                      d=d, e=e, sleep_stage0=_bits(v, 44, 42), sleep_stage1=_bits(v, 47, 45),
                      h=_bits(v, 55, 48), activity_avg=(d + e) / 2.0)
    elif kind == 1:
        result["event_type"] = _bits(v, 10, 8)
    elif kind == 2:
        result.update(a=_bits(v, 19, 7), b=_bits(v, 27, 20), c=_bits(v, 35, 28),
                      d=_bits(v, 43, 36), e=_bits(v, 51, 44), f=_bits(v, 55, 52),
                      g=_bits(v, 59, 56))
    return result


_DECODERS = {
    0x00: decode_protocol_version,
    0x84: decode_battery_reading,
    0x32: decode_epoch_response,
    0x35: decode_epoch_response,
    0xC4: decode_heart_rate_response,
    0xA1: decode_heart_rate_notification,
}


def decode_payload(msg_type: int, payload: bytes) -> dict:
    if not 0 <= msg_type <= 0xFF:
        raise ValueError("expected an unsigned byte opcode")
    decoder = _DECODERS.get(msg_type)
    fields = decoder(payload) if decoder else {"raw_hex": payload.hex()}
    return dict(opcode=msg_type, name=OPCODES.get(msg_type, "Unknown"), **fields)
