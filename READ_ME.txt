QUADCOPTER FLIGHT CONTROLLER - SETUP & DASHBOARD GUIDE

Needs: Logisim-evolution 5.1.0 and Chrome.

1. Keep Dashboard.jar and quadcopter_dashboard.circ together in the same folder
   and do not rename them. Never double-click Dashboard.jar.
   (Original files are backed up in backup_original/.)
2. Mac only: move the folder to the Desktop, then run this in Terminal:
   xattr -dr com.apple.quarantine ~/Desktop/drone
3. Quit Logisim if it is open, then open quadcopter_dashboard.circ.
   Start the simulation (or click Take off in the dashboard to auto-start at 64 Hz).
4. In Chrome open:
   http://127.0.0.1:8765         (Engineer view: 3D control station + two-way sync)
   http://127.0.0.1:8765/storm   (Demo view: full-screen 3D drone & storm showcase)

ENGINEER VIEW CONTROLS (two-way synced with Logisim sw_* fields)
- Toggles: Arm, Brake (D), Drift (I), Sensor Fault, Reset Pin
- Throttle slider: 0 to 60 (paused from overwrites while dragging)
- Kicks (Roll / Pitch / Yaw):
    Push - holds until |angle| reaches 16 or 3 seconds pass, then releases
    Hold - keeps the kick pin asserted until toggled off
- Scenarios: Take off, Gentle breeze, Strong gust, Storm, Show all three, Reset
- Always-visible Disarm button (cuts throttle and disarms immediately)
- Controls disable automatically when offline, in Demo mode, or during Replay.
- Note: Take off switches Brake (D) ON when a new circuit reports dterm = 0,
  unless you manually turned Brake OFF on the dashboard.

KEYBOARD SHORTCUTS (Engineer view)
  Space   Disarm immediately        T   Take off
  A       Toggle Arm                B   Toggle Brake (D)
  I       Toggle Drift (I)          F   Toggle Sensor Fault
  1/2/3   Push Roll / Pitch / Yaw   R   Reset
  Up/Down Throttle +/- 2            M   Mission / Instruments view
  D       Toggle Demo mode

3D CAMERA (both views)
- Drag with mouse to orbit, scroll wheel to zoom, double-click to reset view.
- Sign convention matches Logisim motor mixing:
    roll > 0  : right side low (banks right, drifts right)
    pitch > 0 : nose low (tips forward, drifts forward)
    yaw > 0   : nose left (counter-clockwise)
- Horizontal drift and lift height are visual effects only (no GPS/position in circuit).
- Disturbance effects (wind, swirl, storm rain/lightning/shake) and the sensor-fault
  ghost drone also appear when switches are flipped inside Logisim.

CIRCUIT FIX INCLUDED
- In circuit "main", comparators at (200,1030) (throttle limit) and (200,3370)
  (safety FSM) are set to Numeric Type = Unsigned so throttle >= 128 does not
  read as negative and stop all motors.
