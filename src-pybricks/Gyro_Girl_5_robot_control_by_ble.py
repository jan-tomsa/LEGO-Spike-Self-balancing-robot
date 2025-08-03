# Gyro Girl v5 - robot
# Motors: left = C, right = E
# Color sensor = A
# Protocol: 8 bytes: 1 letter + 3 digits (power) + 1 sign (+/-) + 3 digits (angle)

from pybricks.hubs import ThisHub
from pybricks.pupdevices import Motor, ColorSensor
from pybricks.parameters import Port, Direction, Stop, Color, Icon, Side
from pybricks.tools import wait, StopWatch

# Standard MicroPython modules
from usys import stdin, stdout
from uselect import poll


def hub_matrix_smiley(hub):
    hub.display.icon(Icon.HAPPY)

def hub_matrix_arrow_up(hub):
    hub.display.icon(Icon.UP)

def hub_matrix_arrow_down(hub):
    hub.display.icon(Icon.DOWN)

def hub_matrix_arrow_square(hub):
    hub.display.icon(Icon.SQUARE)

def hub_matrix_arrow_x(hub):
    hub.display.icon(Icon.TRIANGLE_DOWN)

# Initialize hub and sensors (actually not broadcasting anything)
hub = ThisHub(broadcast_channel=2, observe_channels=[1])

cl_sens = ColorSensor(Port.C)

# Initialize motors
left_motor = Motor(Port.A, Direction.CLOCKWISE)
right_motor = Motor(Port.E, Direction.COUNTERCLOCKWISE)

# PID coefficients - INCREASED FOR FASTER RESPONSE
kp = 14
ki = 1.0
kd = 40

RT_STRAIGHT = 87.80  # balance angle
RT_BACKWARD = RT_STRAIGHT - 1
RT_BACKWARD_FAST = RT_BACKWARD -1
RT_BACKWARD_MAX = RT_BACKWARD - 4
RT_FORWARD = RT_STRAIGHT + 1
RT_FORWARD_FAST = RT_FORWARD + 1
RT_FORWARD_MAX = RT_FORWARD + 4

roll_target = 87.80  # ADJUST THIS based on what you saw above

# Working variables
integral = 0
error = 0
start_target = 0
derivative = 0
prev_error = 0
result = 0
ks = -0.6
start = 0

# Reset motor position
left_motor.reset_angle(0)

hub.display.orientation(Side.LEFT)

# Set hub orientation and display smiley
hub_matrix_smiley(hub)

# Initialize stopwatch for grace period
stopwatch = StopWatch()
grace_period = 1

counter = 0
driving_angle = 0


# Register stdin for polling. This allows
# you to wait for incoming data without blocking.
keyboard = poll()
keyboard.register(stdin)


# print("=== BALANCING MODE ===")
# print("Starting balance loop...")

hub.speaker.beep()

# Main balancing loop
while True:

    # Let the remote program know we are ready for a command.
    stdout.buffer.write(b"rdy")
    stdout.flush()

    while not keyboard.poll(0):

        # Get current roll angle
        roll_angle = hub.imu.tilt()[1]
        
        # Check if robot has fallen over (outside balance range)
        if roll_angle > 120 or roll_angle < 60:
            print(f"Robot fell over! Angle: {roll_angle}, counter: {counter}")
            break
        
        # PID calculation
        error = roll_target - roll_angle
        integral = integral + (error * 0.25)
        derivative = error - prev_error
        prev_error = error
        
        # Get motor position
        deg_counted = left_motor.angle()
        start = (start_target - deg_counted)
        
        # Calculate motor power
        result = (error * kp) + (integral * ki) + (derivative * kd) + (start * ks)
        
        # Apply motor power with steering
        power = int(result)

        # CLAMP POWER TO REASONABLE LIMITS
        if power > 150:
            power = 150
        elif power < -150:
            power = -150

        if driving_angle == 0:
            # Go straight
            left_motor.dc(power)
            right_motor.dc(power)
        else:
            # Turn while balancing
            turn_power = power * driving_angle / 100
            left_motor.dc(power - turn_power)
            right_motor.dc(power + turn_power)
        
        counter += 1
        wait(2)  # Reduced delay for faster response

    if roll_angle > 120 or roll_angle < 60:
        break

    hub_matrix_arrow_x(hub)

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
        ctrl_pitch = int(cmd[1:4]) * direction
        angle_sign = 1 if cmd[4:5] == b"+" else -1
        driving_angle = int(cmd[5:8]) * angle_sign

        hub.display.number(driving_angle)

        roll_target = RT_STRAIGHT - (ctrl_pitch / 10)
        # roll_target = RT_STRAIGHT + direction
        if roll_target > RT_STRAIGHT:
            stdout.buffer.write(b"+\n")
            stdout.flush()
            hub.display.icon(Icon.ARROW_DOWN)
        if roll_target < RT_STRAIGHT:
            stdout.buffer.write(b"-\n")
            stdout.flush()
            hub.display.icon(Icon.ARROW_UP)

        # CLAMP roll_target to reasonable limit
        if roll_target > RT_FORWARD_MAX:
            roll_target = RT_FORWARD_MAX
        elif roll_target < RT_BACKWARD_MAX:
            roll_target = RT_BACKWARD_MAX


    # if counter % 10 == 0:  # Print every 10th iteration
        # print(f"roll_target: {roll_target}, driving_angle: {driving_angle}\n")
    

# Stop motors and show sleep image
left_motor.stop()
right_motor.stop()

# Display sleep pattern
hub.display.icon(Icon.SAD)
print("=== PROGRAM ENDED ===")