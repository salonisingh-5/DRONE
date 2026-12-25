package dash;

import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.CircuitState;
import com.cburch.logisim.circuit.Simulator;
import com.cburch.logisim.comp.Component;
import com.cburch.logisim.data.BitWidth;
import com.cburch.logisim.data.Bounds;
import com.cburch.logisim.data.Value;
import com.cburch.logisim.instance.InstanceFactory;
import com.cburch.logisim.instance.InstancePainter;
import com.cburch.logisim.instance.InstanceState;
import com.cburch.logisim.instance.Port;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.proj.Projects;
import com.cburch.logisim.std.wiring.Pin;
import com.cburch.logisim.tools.AddTool;
import com.cburch.logisim.tools.Library;
import com.cburch.logisim.tools.Tool;
import com.cburch.logisim.util.StringGetter;

import javax.swing.SwingUtilities;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Lib extends Library {
    private final List<Tool> tools;

    public Lib() {
        this.tools = List.of(new AddTool(new Probe()));
    }

    @Override
    public String getDisplayName() {
        return "Dashboard";
    }

    @Override
    public String getName() {
        return "Dashboard";
    }

    @Override
    public List<Tool> getTools() {
        return tools;
    }

    static class Probe extends InstanceFactory {
        static final String[] N = {
            "m1", "m2", "m3", "m4",
            "roll", "pitch", "yaw",
            "armed", "flying", "failsafe"
        };
        static boolean started = false;
        static final Set<Project> seen = ConcurrentHashMap.newKeySet();
        static final Set<Project> gainsInitialized = ConcurrentHashMap.newKeySet();
        static final List<String> OK = List.of(
            "reset", "arm", "throttle", "dterm",
            "kick_roll", "kick_pitch", "kick_yaw",
            "sensor_fault", "iterm",
            "kp", "kd", "ki",
            "motor_fail1", "motor_fail2", "motor_fail3", "motor_fail4",
            "bat_reset", "fast_drain",
            "target_roll", "target_pitch", "target_yaw"
        );

        // Real control-loop counter inferred from circuit LOOPEN tunnel or CNT pin transitions
        private static volatile long loopCount = 0L;
        private static volatile long lastCnt = -1L;

        Probe() {
            super("Dashboard", new StringGetter() {
                @Override
                public String toString() {
                    return "Dashboard";
                }
            });
            setOffsetBounds(Bounds.create(0, -20, 100, 210));
            Port[] ports = new Port[N.length];
            for (int i = 0; i < N.length; i++) {
                ports[i] = new Port(0, i * 20, "input", i < 7 ? 8 : 1);
            }
            setPorts(ports);
            start();
        }

        @Override
        public void paintInstance(InstancePainter painter) {
            painter.drawBounds();
            painter.drawPorts();
            Bounds b = painter.getBounds();
            painter.getGraphics().drawString("Dashboard", b.getX() + 20, b.getY() + 14);
        }

        @Override
        public void propagate(InstanceState state) {
            Project proj = state.getProject();
            if (proj != null) {
                seen.add(proj);
                if (gainsInitialized.add(proj)) {
                    // Initialize kp/kd/ki pins once on project load to match original circuit constants (4, 2, 1)
                    SwingUtilities.invokeLater(() -> {
                        initDefaultGains(proj);
                    });
                }
            }
            start();
        }

        private static void initDefaultGains(Project project) {
            Circuit circuit = project.getLogisimFile().getMainCircuit();
            CircuitState cs = project.getCircuitState(circuit);
            for (Component c : circuit.getNonWires()) {
                if (!"Pin".equals(c.getFactory().getName())) continue;
                String label = c.getAttributeSet().getValue(StdAttr.LABEL);
                int defVal;
                if ("kp".equals(label)) defVal = 4;
                else if ("kd".equals(label)) defVal = 2;
                else if ("ki".equals(label)) defVal = 1;
                else continue;
                Value cur = cs.getValue(c.getEnd(0).getLocation());
                if (!cur.isFullyDefined() || cur.toLongValue() == 0L) {
                    InstanceState is = cs.getInstanceState(c);
                    BitWidth w = c.getEnd(0).getWidth();
                    Pin.FACTORY.driveInputPin(is, Value.createKnown(w, defVal));
                    is.fireInvalidated();
                }
            }
            project.getSimulator().nudge();
        }

        static String read() {
            List<Project> projects = new ArrayList<>(Projects.getOpenProjects());
            if (projects.isEmpty()) {
                projects.addAll(seen);
            }
            projects.sort(Comparator.comparing(p -> !p.getSimulator().isAutoTicking()));

            for (Project project : projects) {
                Circuit circuit = project.getLogisimFile().getMainCircuit();
                for (Component comp : circuit.getNonWires()) {
                    if (!(comp.getFactory() instanceof Probe)) {
                        continue;
                    }
                    CircuitState cs = project.getCircuitState(circuit);
                    StringBuilder sb = new StringBuilder("{");
                    for (int i = 0; i < N.length; i++) {
                        Value val = cs.getValue(comp.getEnd(i).getLocation());
                        String str = "null";
                        if (val.isFullyDefined()) {
                            long v = val.toLongValue();
                            if (i >= 4 && i < 7 && v > 127L) {
                                v -= 256L;
                            }
                            str = Long.toString(v);
                        }
                        if (i > 0) sb.append(',');
                        sb.append('"').append(N[i]).append("\":").append(str);
                    }

                    // Expose real sw_<pin> values for all allowed input pins
                    long rstVal = 0;
                    for (Component c : circuit.getNonWires()) {
                        if (!"Pin".equals(c.getFactory().getName())) continue;
                        String label = c.getAttributeSet().getValue(StdAttr.LABEL);
                        if (label == null || !OK.contains(label)) continue;
                        Value v = cs.getValue(c.getEnd(0).getLocation());
                        if (v.isFullyDefined()) {
                            long lv = v.toLongValue();
                            if ("reset".equals(label)) rstVal = lv;
                            if (label.startsWith("target_") && lv > 127L) lv -= 256L;
                            sb.append(",\"sw_").append(label).append("\":").append(lv);
                        }
                    }

                    // Track real control-loop count from Register/Counter named CNT if present
                    if (rstVal == 1L) {
                        loopCount = 0L;
                        lastCnt = -1L;
                    } else {
                        for (Component c : circuit.getNonWires()) {
                            if (!"Tunnel".equals(c.getFactory().getName())) continue;
                            String label = c.getAttributeSet().getValue(StdAttr.LABEL);
                            if ("CNT".equals(label)) {
                                Value v = cs.getValue(c.getEnd(0).getLocation());
                                if (v.isFullyDefined()) {
                                    long curLoop = v.toLongValue() >>> 4;
                                    if (lastCnt >= 0 && curLoop != lastCnt) {
                                        loopCount++;
                                    }
                                    lastCnt = curLoop;
                                    break;
                                }
                            }
                        }
                    }
                    sb.append(",\"loop\":").append(loopCount);

                    // Expose battery telemetry from main circuit tunnels (Feature 5)
                    long batPct = 100L, batWarn = 0L, batLand = 0L;
                    for (Component c : circuit.getNonWires()) {
                        if (!"Tunnel".equals(c.getFactory().getName())) continue;
                        String label = c.getAttributeSet().getValue(StdAttr.LABEL);
                        if ("BAT".equals(label)) {
                            Value v = cs.getValue(c.getEnd(0).getLocation());
                            if (v.isFullyDefined()) {
                                long rawBat = v.toLongValue();
                                batPct = Math.min(100L, (rawBat * 100L) / 1800L);
                            }
                        } else if ("BAT_WARN".equals(label)) {
                            Value v = cs.getValue(c.getEnd(0).getLocation());
                            if (v.isFullyDefined()) batWarn = v.toLongValue();
                        } else if ("BAT_LAND".equals(label)) {
                            Value v = cs.getValue(c.getEnd(0).getLocation());
                            if (v.isFullyDefined()) batLand = v.toLongValue();
                        }
                    }
                    sb.append(",\"battery\":").append(batPct);
                    sb.append(",\"bat_warn\":").append(batWarn);
                    sb.append(",\"bat_land\":").append(batLand);
                    sb.append('}');
                    return sb.toString();
                }
            }
            return "{}";
        }

        static void set(String pin, int value) {
            SwingUtilities.invokeLater(() -> {
                List<Project> projects = new ArrayList<>(Projects.getOpenProjects());
                if (projects.isEmpty()) {
                    projects.addAll(seen);
                }
                for (Project project : projects) {
                    Circuit circuit = project.getLogisimFile().getMainCircuit();
                    boolean hasProbe = circuit.getNonWires().stream()
                        .anyMatch(c -> c.getFactory() instanceof Probe);
                    if (!hasProbe) continue;

                    Simulator sim = project.getSimulator();
                    if (!sim.isAutoTicking()) {
                        sim.setTickFrequency(64.0);
                        sim.setAutoPropagation(true);
                        sim.setAutoTicking(true);
                    }
                    CircuitState cs = project.getCircuitState(circuit);
                    for (Component c : circuit.getNonWires()) {
                        if (!"Pin".equals(c.getFactory().getName())) continue;
                        String label = c.getAttributeSet().getValue(StdAttr.LABEL);
                        if (!pin.equals(label)) continue;
                        InstanceState is = cs.getInstanceState(c);
                        BitWidth w = c.getEnd(0).getWidth();
                        Pin.FACTORY.driveInputPin(is, Value.createKnown(w, value));
                        is.fireInvalidated();
                        sim.nudge();
                    }
                    return;
                }
            });
        }

        static synchronized void start() {
            if (started) return;
            started = true;
            try {
                ServerSocket server = new ServerSocket(8765, 20, InetAddress.getByName("127.0.0.1"));
                Thread t = new Thread(() -> serve(server), "dashboard-http");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                System.err.println("Dashboard server failed: " + e);
            }
        }

        private static void serve(ServerSocket server) {
            while (true) {
                try (Socket sock = server.accept()) {
                    sock.setSoTimeout(1000);
                    BufferedReader in = new BufferedReader(
                        new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8)
                    );
                    String reqLine = in.readLine();
                    if (reqLine == null) continue;

                    boolean hasHeader = false;
                    String line;
                    while ((line = in.readLine()) != null && !line.isEmpty()) {
                        if (line.toLowerCase().startsWith("x-drone:")) {
                            String val = line.substring(8).trim();
                            if ("1".equals(val)) hasHeader = true;
                        }
                    }

                    String[] parts = reqLine.split(" ");
                    String method = parts.length > 0 ? parts[0] : "";
                    String path = parts.length > 1 ? parts[1] : "/";
                    boolean isJson = !"/".equals(path) && !"/storm".equals(path);
                    String status = "200 OK";
                    byte[] body;

                    if (path.startsWith("/set/")) {
                        String[] segs = path.substring(5).split("/");
                        if (!"POST".equals(method) || !hasHeader) {
                            status = "403 Forbidden";
                            body = "{\"error\":\"forbidden\"}".getBytes(StandardCharsets.UTF_8);
                        } else if (segs.length < 2 || !OK.contains(segs[0])) {
                            status = "400 Bad Request";
                            body = "{\"error\":\"invalid_pin\"}".getBytes(StandardCharsets.UTF_8);
                        } else {
                            try {
                                int v = Integer.parseInt(segs[1]);
                                set(segs[0], v);
                                body = "{}".getBytes(StandardCharsets.UTF_8);
                            } catch (NumberFormatException nfe) {
                                status = "400 Bad Request";
                                body = "{\"error\":\"invalid_value\"}".getBytes(StandardCharsets.UTF_8);
                            }
                        }
                        isJson = true;
                    } else if (isJson) {
                        body = read().getBytes(StandardCharsets.UTF_8);
                    } else {
                        String resPath = "/".equals(path) ? "/dash/index.html" : "/dash/storm.html";
                        try (InputStream is = Lib.class.getResourceAsStream(resPath)) {
                            body = is != null ? is.readAllBytes() : new byte[0];
                        }
                    }

                    String contentType = isJson ? "application/json" : "text/html; charset=utf-8";
                    String headers = "HTTP/1.1 " + status + "\r\n"
                        + "Content-Type: " + contentType + "\r\n"
                        + "Content-Length: " + body.length + "\r\n"
                        + "Cache-Control: no-store\r\n"
                        + "Connection: close\r\n\r\n";
                    OutputStream out = sock.getOutputStream();
                    out.write(headers.getBytes(StandardCharsets.UTF_8));
                    out.write(body);
                    out.flush();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
