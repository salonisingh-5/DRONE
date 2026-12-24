QUADCOPTER FLIGHT CONTROLLER - SETUP

Needs: Logisim-evolution 5.1.0 and Chrome.

1. Unzip. Keep both files together in the "drone" folder and do not rename them.
   Never double-click Dashboard.jar.
2. Mac only: move the "drone" folder to the Desktop, then run this in Terminal:
   xattr -dr com.apple.quarantine ~/Desktop/drone
3. Quit Logisim if it is open, then open quadcopter_dashboard.circ.
4. In Chrome open:
   http://127.0.0.1:8765/storm   (demo view)
   http://127.0.0.1:8765         (engineer view)
5. Press "Take off" on the demo view, or in Logisim: start the simulation and set
   reset 1 then 0, dterm 1, arm 1, throttle 40.
   To push the drone: kick_roll 1, count "one", then 0.
