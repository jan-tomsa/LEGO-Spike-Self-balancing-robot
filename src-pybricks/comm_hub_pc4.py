# Demo of PC communication with a Pybricks hub - HUB side
# This program runs on the hub and listens for commands from a PC.
# Protocol: 4 bytes: 1 letter + 3 digits
# https://pybricks.com/projects/tutorials/wireless/hub-to-device/pc-communication/
from pybricks.pupdevices import Motor
from pybricks.parameters import Port
from pybricks.tools import wait

# Standard MicroPython modules
from usys import stdin, stdout
from uselect import poll

motor = Motor(Port.A)

# Optional: Register stdin for polling. This allows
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

    # Read four bytes: 1 letter + 3 digits
    cmd = stdin.buffer.read(4)

    if not cmd:
        continue

    # Parse the command
    if cmd == b"byee":
        break
    elif len(cmd) == 4 and (cmd[0:1] == b"f" or cmd[0:1] == b"b") and cmd[1:4].isdigit():
        direction = 1 if cmd[0:1] == b"f" else -1
        power = int(cmd[1:4])
        motor.dc(direction * power)
    else:
        motor.stop()

