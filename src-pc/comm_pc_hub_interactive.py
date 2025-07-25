# Interactive PC communication with a Pybricks hub - PC side
# This program runs on the PC and sends commands to a hub based on arrow key input.
# https://pybricks.com/projects/tutorials/wireless/hub-to-device/pc-communication/

# SPDX-License-Identifier: MIT
# Copyright (c) 2020 Henrik Blidh
# Copyright (c) 2022-2023 The Pybricks Authors

"""
Interactive example for computer-to-hub communication.

Requires Pybricks firmware >= 3.3.0.
"""

import asyncio
from contextlib import suppress
from bleak import BleakScanner, BleakClient
import sys

# Use msvcrt for Windows keypress detection
import msvcrt

PYBRICKS_COMMAND_EVENT_CHAR_UUID = "c5f50002-8280-46da-89f4-6d8051e4aeef"

# Replace this with the name of your hub if you changed
# it when installing the Pybricks firmware.
# HUB_NAME = "Spajk-brick"
HUB_NAME = "Pybricks Hub"


def get_key():
    """Wait for a key press and return the key name (left/right/esc/other)."""
    while True:
        key = msvcrt.getch()
        if key == b'\xe0':  # Special keys (arrows, f keys, ins, del, etc.)
            key2 = msvcrt.getch()
            if key2 == b'K':
                return 'left'
            elif key2 == b'M':
                return 'right'
            elif key2 == b'H':
                return 'up'
            elif key2 == b'P':
                return 'down'
        elif key == b'\x1b':
            return 'esc'
        # Ignore other keys


async def main():
    main_task = asyncio.current_task()

    def handle_disconnect(_):
        print("Hub was disconnected.")

        # If the hub disconnects before this program is done,
        # cancel this program so it doesn't get stuck waiting
        # forever.
        if not main_task.done():
            main_task.cancel()

    ready_event = asyncio.Event()

    def handle_rx(_, data: bytearray):
        if data[0] == 0x01:  # "write stdout" event (0x01)
            payload = data[1:]
            if payload == b"rdy":
                ready_event.set()
            else:
                print("Received:", payload)

    # Do a Bluetooth scan to find the hub.
    device = await BleakScanner.find_device_by_name(HUB_NAME)
    if device is None:
        print(f"could not find hub with name: {HUB_NAME}")
        return

    # Connect to the hub.
    async with BleakClient(device, handle_disconnect) as client:

        # Subscribe to notifications from the hub.
        await client.start_notify(PYBRICKS_COMMAND_EVENT_CHAR_UUID, handle_rx)

        # Shorthand for sending some data to the hub.
        async def send(data):
            # Wait for hub to say that it is ready to receive data.
            await ready_event.wait()
            # Prepare for the next ready event.
            ready_event.clear()
            # Send the data to the hub.
            await client.write_gatt_char(
                PYBRICKS_COMMAND_EVENT_CHAR_UUID,
                b"\x06" + data,  # prepend "write stdin" command (0x06)
                response=True
            )

        async def send_command(power_, angle_):
            abs_power = abs(power_)
            drive_direction = 'f' if power_ >= 0 else 'b'
            angle_sign = '+' if angle_ >= 0 else '-'
            data = f"{drive_direction}{abs_power:03d}{angle_sign}{abs(angle_):03d}".encode()
            print(f"Sending '{data}'.")
            # Wait for hub to say that it is ready to receive data.
            await ready_event.wait()
            # Prepare for the next ready event.
            ready_event.clear()
            # Send the data to the hub.
            await client.write_gatt_char(
                PYBRICKS_COMMAND_EVENT_CHAR_UUID,
                b"\x06" + data,  # prepend "write stdin" command (0x06)
                response=True
            )


        print("Start the program on the hub now with the button.")
        print("Press UP or DOWN arrow to send command. ESC to quit.")

        # Example parameters
        power = 0
        angle = 0
        angle_sign = '+'

        while True:
            print("Waiting for key...", end="", flush=True)
            key = await asyncio.get_event_loop().run_in_executor(None, get_key)
            print("\r", end="")
            if key == 'up':
                power += 10
                if power > 100:
                    power = 100
                # Format: 1 letter (f), 3 digits (power), 1 sign, 3 digits (angle)
                # cmd = f"f{power:03d}{angle_sign}{abs(angle):03d}".encode()
                # print(f"Sending '{cmd}'.")
                await send_command(power, angle)
            elif key == 'down':
                power -= 10
                if power < -100:
                    power = -100
                # cmd = f"b{power:03d}{angle_sign}{abs(angle):03d}".encode()
                # print(f"Sending '{cmd}'.")
                await send_command(power, angle)
            elif key == 'left':
                angle -= 10
                if angle < -90:
                    angle = -90
                print(f"Turning left to angle {angle}°.")
                # cmd = f"f{power:03d}{angle_sign}{abs(angle):03d}".encode()
                # print(f"Sending '{cmd}'.")
                await send_command(power, angle)
            elif key == 'right':
                angle += 10
                if angle > 90:
                    angle = 90
                print(f"Turning right to angle {angle}°.")
                # cmd = f"f{power:03d}{angle_sign}{abs(angle):03d}".encode()
                # print(f"Sending '{cmd}'.")
                await send_command(power, angle)
            elif key == 'esc':
                print("Exiting and sending stop command.")
                await send(b"byeeeeee")
                break

        print("done.")

    # Hub disconnects here when async with block exits.


# Run the main async program.
if __name__ == "__main__":
    with suppress(asyncio.CancelledError):
        asyncio.run(main())
