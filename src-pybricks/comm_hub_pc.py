# Demo of PC communication with a Pybricks hub - HUB side
# This program runs on the hub and listens for commands from a PC.
# https://pybricks.com/projects/tutorials/wireless/hub-to-device/pc-communication/
from pybricks.hubs import PrimeHub
from pybricks.pupdevices import Motor
from pybricks.parameters import Port
from pybricks.tools import wait

# Standard MicroPython modules
from usys import stdin, stdout
from uselect import poll

# Initialize the hub.
hub = PrimeHub()

# Initialize the motor on Port A.
motor = Motor(Port.A)

# Register stdin for polling. This allows
# you to wait for incoming data without blocking.
keyboard = poll()
keyboard.register(stdin)

while True:

    # Let the remote program know we are ready for a command.
    stdout.buffer.write(b"rdy")

    # Optional: Check available input.
    while not keyboard.poll(0):
        # Optional: Do something here.
        wait(10)

    # Read eight bytes: 1 letter + 3 digits (power) + 1 sign (+/-) + 3 digits (angle)
    cmd = stdin.buffer.read(8)

    if not cmd:
        continue

    # Parse the command
    if cmd == b"byeeeeee":
        break
    elif (
        len(cmd) == 8
        and (cmd[0:1] == b"f" or cmd[0:1] == b"b")
        and cmd[1:4].isdigit()
        and (cmd[4:5] == b"+" or cmd[4:5] == b"-")
        and cmd[5:8].isdigit()
    ):
        direction = 1 if cmd[0:1] == b"f" else -1
        power = int(cmd[1:4])
        angle_sign = 1 if cmd[4:5] == b"+" else -1
        angle = int(cmd[5:8]) * angle_sign
        # Display angle on hub matrix
        hub.display.number(angle)
        motor.dc(direction * power)
    else:
        motor.stop()

