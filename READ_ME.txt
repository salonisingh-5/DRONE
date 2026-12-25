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

DEMO VIEW (/storm) - LIVE ANGLE GRAPH (Feature 1)
- Scrolling real-time graph of roll, pitch, and yaw with +/-60 failsafe guide lines.
- Vertical dashed markers for each kick (KICK R / KICK P / KICK Y) and brake
  transitions (BRK ON / BRK OFF).
- Click "Keep ref" to freeze the current run as a faded dashed line so you can
  compare Brake ON vs Brake OFF. Click "Clear" to remove the reference line.

ENGINEER VIEW (/) - RECOVERY SCORE & CSV EXPORT (Feature 2)
- Tracks each kick (rising edge of kick_roll/pitch/yaw or |angle| >= 12).
- Records peak tilt, time to settle within +/-5 and stay there for 3 estimated
  control loops (~0.5 s/loop at 64 Hz; labeled as an estimate until Lib.java
  adds a real loop counter), or "failed" if failsafe triggers.
- Displays a Kick Recovery Results table with "Download CSV" and "Clear".

ENGINEER VIEW (/) - P, I, D GAIN SLIDERS & 16-BIT MAC (Feature 3)
- Input pins kp (default 4, range 0..10), ki (default 1, range 0..4), and
  kd (default 2, range 0..8) replace the fixed gain constants in "main".
- Shared MAC (MULA, MULB, PROD, ACC, URAW, clamp) AND integrator path
  (TR_R/P/Y, AXIS.TR, TRR, IA, INTN) are widened to 16-bit signed so gains
  cannot overflow or reverse sign (worst-case |acc| = 1376 vs +/-32767;
  ki=4, E4=32 gives TR=+128 instead of wrapping to -128).
- Engineer view adds P/I/D sliders + "Reset gains" button, and Lib.java
  exposes a real "loop" counter from the circuit's CNT tunnel for recovery.
- Java source: src/dash/Lib.java. Build script: build.ps1.

ENGINEER VIEW (/) - SINGLE MOTOR FAILURE (Feature 4)
- Input pins motor_fail1..motor_fail4 force MOT1..MOT4 (and PWM1..PWM4) to 0
  at the output stage. The PID controller is NOT told which motor failed.
- Compact M1/M2/M3/M4 "Motor fail" toggles in the Engineer view sync two-way
  with sw_motor_fail1..4. No fake recovery is performed; failsafe triggers
  normally if attitude exceeds limits.
  (Plant fix: AXIS now has an 8-bit FD input added only to the fake-drone
   plant rate adder. Lost thrust D_i = MF_i ? (M_i_ok >> 2) : 0 produces:
     FD_R = (D2 + D4) - (D1 + D3)
     FD_P = (D1 + D2) - (D3 + D4)
     FD_Y = (D2 + D3) - (D1 + D4)
   so each dead motor creates a real continuing torque matching the mixer
   and trips failsafe before any angle wraps.)

ENGINEER VIEW (/) - LOW BATTERY WARNING & AUTO-LANDING (Feature 5)
- 16-bit battery counter BAT (0..1800 -> 0..100%) reloads to 100% on reset or bat_reset.
- Drain per control loop (~0.5 s at 64 Hz): base = (T_raw >> 4) + 1;
  fast_drain = 1 multiplies drain by 16x for demonstrations.
  Loop counts (empty / 20% warn / 10% auto-land):
    T= 0, fast=0: 1800 loops (~15 min)  | warn 1440 | land 1620
    T=20, fast=0:  900 loops (~7.5 min) | warn  720 | land  810
    T=40, fast=0:  600 loops (~5.0 min) | warn  480 | land  540
    T=60, fast=0:  450 loops (~3.75 min)| warn  360 | land  405
    T=20, fast=1:   57 loops (~28.5 s)  | warn   45 | land   51
    T=40, fast=1:   38 loops (~19.0 s)  | warn   30 | land   34
    T=60, fast=1:   29 loops (~14.5 s)  | warn   23 | land   26
- Warning (bat_warn) asserts at <= 20% (BAT <= 360); auto-landing (bat_land)
  asserts at <= 10% (BAT <= 180) and caps throttle smoothly to 0
  (T_cap = BAT >> 2), then disarms at 0%. Failsafe keeps priority.
- Dashboard shows live Battery % bar, "Fast drain" toggle, and "Recharge" button.

ENGINEER VIEW (/) - STEERING COMMANDS (Feature 6)
- Input pins target_roll, target_pitch (hardware-clamped to +/-30, well inside
  the +/-60 failsafe limit), and target_yaw (8-bit two's complement, wraps
  shortest-path across +/-128).
- AXIS error subtractor changed from (0 - EST) to (TGT - EST). At target = 0,
  behavior is identical to the previous version.
- Dashboard adds Roll (+/-30), Pitch (+/-30), and Yaw (+/-40) steering sliders
  that return to 0 on release (unless "Hold" is checked), plus "Level (0)".
  (Yaw failsafe fix: internal target TGT_Y_eff ramps toward target_yaw along
   the shortest wrapped path at +/-8 per loop; yaw failsafe now checks wrapped
   heading error |EST_Y - TGT_Y_eff| > 60 so large headings like +/-120 do not
   trip failsafe. Roll and pitch still check absolute angle. Identical at 0.)
