import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;

public class Boomboomsim extends JPanel implements ActionListener, MouseListener, MouseMotionListener, KeyListener {
    private static final int WIDTH = 900;
    private static final int HEIGHT = 700;

    private final Timer timer = new Timer(16, this);

    // --- State Management ---
    // 0 = Main Menu, 1 = 3D Editor, 2 = Free Flight, 3 = Silo Campaign
    private int gameState = 0; 
    private int selectedMenuIndex = 0;
    private final String[] menuOptions = {
        "1. BUILD MISSILE MODEL (3D EDITOR)",
        "2. LEARN TO FLY (FREE FLIGHT)",
        "3. SILO LAUNCH CAMPAIGN",
        "4. QUIT GAME"
    };

    // --- 3D Mesh Geometry ---
    static class Point3D {
        double x, y, z;
        Point3D(double x, double y, double z) {
            this.x = x; this.y = y; this.z = z;
        }
    }

    static class Edge {
        int p1, p2;
        Edge(int p1, int p2) { this.p1 = p1; this.p2 = p2; }
    }

    private final List<Point3D> customVertices = new ArrayList<>();
    private final List<Edge> customEdges = new ArrayList<>();
    private int selectedVertexIndex = -1;

    // --- Flight Dynamics & Telemetry ---
    private double posX = 0, posY = 0, posZ = 0;
    private double velX = 0, velY = 0, velZ = 0;

    // Orientation angles (Pitch & Yaw)
    private double pitch = 0, yaw = 0;
    private double angVelPitch = 0, angVelYaw = 0;

    // Editor Camera Tracking
    private double editorCamX = 0, editorCamY = 0;
    private int lastMouseX, lastMouseY;

    // Controls
    private boolean keyW, keyS, keyA, keyD, keyThrust, keyR;

    // Campaign Telemetry
    private long startTime;
    private double elapsedTime = 0;
    private boolean crashed = false;
    private boolean targetHit = false;
    private int checkpointsPassed = 0;

    // Course Elements
    private final List<CourseElement> elements = new ArrayList<>();
    private static final double COURSE_LENGTH = 300.0;

    static class CourseElement {
        double x, y, z;
        double radius;
        boolean isPillar;
        boolean passed = false;

        CourseElement(double x, double y, double z, double radius, boolean isPillar) {
            this.x = x; this.y = y; this.z = z;
            this.radius = radius;
            this.isPillar = isPillar;
        }
    }

    public Boomboomsim() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setBackground(new Color(10, 14, 22));
        setFocusable(true);

        addMouseListener(this);
        addMouseMotionListener(this);
        addKeyListener(this);

        loadDefaultMesh();
        timer.start();
    }

    private void loadDefaultMesh() {
        customVertices.clear();
        customEdges.clear();

        // Default Wireframe Geometry
        customVertices.add(new Point3D(0.0, 0.0, 1.2));   // 0: Nose
        customVertices.add(new Point3D(0.0, -0.15, 0.6)); // 1: Top Front
        customVertices.add(new Point3D(0.15, 0.0, 0.6));  // 2: Right Front
        customVertices.add(new Point3D(0.0, 0.15, 0.6));  // 3: Bottom Front
        customVertices.add(new Point3D(-0.15, 0.0, 0.6)); // 4: Left Front
        customVertices.add(new Point3D(0.0, -0.15, -0.6));// 5: Top Rear
        customVertices.add(new Point3D(0.15, 0.0, -0.6)); // 6: Right Rear
        customVertices.add(new Point3D(0.0, 0.15, -0.6)); // 7: Bottom Rear
        customVertices.add(new Point3D(-0.15, 0.0, -0.6));// 8: Left Rear
        customVertices.add(new Point3D(0.0, -0.4, -0.7)); // 9: Top Fin
        customVertices.add(new Point3D(0.4, 0.0, -0.7));  // 10: Right Fin
        customVertices.add(new Point3D(0.0, 0.4, -0.7));  // 11: Bottom Fin
        customVertices.add(new Point3D(-0.4, 0.0, -0.7)); // 12: Left Fin
        customVertices.add(new Point3D(0.0, 0.0, -0.8));  // 13: Engine Nozzle

        int[][] defaultEdges = {
            {0, 1}, {0, 2}, {0, 3}, {0, 4}, {1, 2}, {2, 3}, {3, 4}, {4, 1},
            {1, 5}, {2, 6}, {3, 7}, {4, 8}, {5, 6}, {6, 7}, {7, 8}, {8, 5},
            {1, 9}, {5, 9}, {2, 10}, {6, 10}, {3, 11}, {7, 11}, {4, 12}, {8, 12},
            {5, 13}, {6, 13}, {7, 13}, {8, 13}
        };
        for (int[] e : defaultEdges) {
            customEdges.add(new Edge(e[0], e[1]));
        }
    }

    private void initCourse() {
        elements.clear();
        posX = 0; posY = 0; posZ = 0;
        velX = 0; velY = 0; velZ = 0;
        pitch = 0; yaw = 0;
        angVelPitch = 0; angVelYaw = 0;
        crashed = false;
        targetHit = false;
        checkpointsPassed = 0;
        startTime = System.currentTimeMillis();

        if (gameState == 3) {
            // Generous Checkpoint & Course Spacing
            for (double z = 25; z < COURSE_LENGTH - 20; z += 22) {
                double cx = Math.sin(z * 0.03) * 1.5;
                double cy = Math.cos(z * 0.03) * 1.2;

                elements.add(new CourseElement(cx, cy, z, 1.25, false));

                if (z > 80 && z % 44 == 0) {
                    elements.add(new CourseElement(cx + 1.2, cy, z + 6, 0.18, true));
                }
            }
            // Target
            elements.add(new CourseElement(Math.sin(COURSE_LENGTH * 0.03) * 1.5, Math.cos(COURSE_LENGTH * 0.03) * 1.2, COURSE_LENGTH, 1.3, true));
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        if (gameState == 0) {
            renderMainMenu(g2);
        } else {
            renderGameScene(g2);
        }
    }

    private void renderMainMenu(Graphics2D g2) {
        g2.setColor(Color.CYAN);
        g2.setFont(new Font("Monospaced", Font.BOLD, 42));
        g2.drawString("BOOMBOOMSIM 3D", WIDTH / 2 - 170, 140);

        g2.setFont(new Font("Monospaced", Font.PLAIN, 18));
        g2.setColor(Color.LIGHT_GRAY);
        g2.drawString("Thrust Vectoring Flight Simulator", WIDTH / 2 - 180, 180);

        g2.setFont(new Font("Monospaced", Font.BOLD, 20));
        for (int i = 0; i < menuOptions.length; i++) {
            if (i == selectedMenuIndex) {
                g2.setColor(Color.YELLOW);
                g2.drawString("> " + menuOptions[i] + " <", WIDTH / 2 - 210, 280 + i * 50);
            } else {
                g2.setColor(Color.WHITE);
                g2.drawString(menuOptions[i], WIDTH / 2 - 180, 280 + i * 50);
            }
        }

        g2.setFont(new Font("Monospaced", Font.ITALIC, 14));
        g2.setColor(Color.GRAY);
        g2.drawString("Controls: Use UP/DOWN arrows to select, ENTER to launch", WIDTH / 2 - 230, HEIGHT - 80);
    }

    private void renderGameScene(Graphics2D g2) {
        int focal = 450;
        int centerX = WIDTH / 2;
        int centerY = HEIGHT / 2;

        if (gameState == 1) { // Editor Grid
            g2.setColor(new Color(25, 35, 50));
            for (int i = -12; i <= 12; i++) {
                g2.drawLine((int) (centerX + editorCamX) + i * 30, 0, (int) (centerX + editorCamX) + i * 30, HEIGHT);
                g2.drawLine(0, (int) (centerY + editorCamY) + i * 30, WIDTH, (int) (centerY + editorCamY) + i * 30);
            }
        } else {
            if (gameState == 3 && posZ < 35) { // Silo Geometry
                g2.setColor(new Color(50, 60, 80));
                for (double sz = 0; sz < 35; sz += 5) {
                    double relZ = sz - posZ;
                    if (relZ > 0.1) {
                        double scale = focal / relZ;
                        int sx = (int) (centerX + (-posX) * scale);
                        int sy = (int) (centerY + (-posY) * scale);
                        int sr = (int) (2.5 * scale);
                        g2.drawOval(sx - sr, sy - sr, sr * 2, sr * 2);
                    }
                }
            }

            // Draw Course relative to locked player view
            for (int i = elements.size() - 1; i >= 0; i--) {
                CourseElement el = elements.get(i);
                double relZ = el.z - posZ;

                if (relZ > 0.5 && relZ < 120) {
                    double scale = focal / relZ;
                    int sx = (int) (centerX + (el.x - posX) * scale);
                    int sy = (int) (centerY + (el.y - posY) * scale);
                    int r = (int) (el.radius * scale);

                    if (el.isPillar) {
                        g2.setColor(el.z >= COURSE_LENGTH ? Color.RED : Color.ORANGE);
                        g2.fillRect(sx - r, sy - r * 2, r * 2, r * 4);
                        g2.setColor(Color.WHITE);
                        g2.drawRect(sx - r, sy - r * 2, r * 2, r * 4);
                    } else {
                        g2.setColor(el.passed ? Color.GREEN : Color.CYAN);
                        g2.setStroke(new BasicStroke(2.5f));
                        g2.drawOval(sx - r, sy - r, r * 2, r * 2);
                        g2.setStroke(new BasicStroke(1.0f));
                    }
                }
            }
        }

        // Hide mesh on success because missile is spent
        if (!targetHit) {
            renderMesh(g2, centerX, centerY, focal);
        }

        // HUD Overlay
        g2.setColor(Color.GREEN);
        g2.setFont(new Font("Monospaced", Font.BOLD, 14));
        g2.drawString("ESC: Return to Menu", 20, 30);

        if (gameState == 1) {
            g2.drawString("Right Click: Draw Point/Edge | Left Click Drag: Pan", 20, 55);
            g2.drawString("Hold R + Drag: Rotate 3D | E: Export | C: Clear", 20, 75);
        } else {
            g2.setColor(Color.WHITE);
            g2.drawString(String.format("TIME: %.2fs", elapsedTime), 20, 55);
            g2.drawString(String.format("ORIENTATION: Pitch %.0f° | Yaw %.0f°", Math.toDegrees(pitch) % 360, Math.toDegrees(yaw) % 360), 20, 75);
            if (gameState == 3) {
                g2.drawString(String.format("CHECKPOINTS: %d", checkpointsPassed), 20, 95);
                g2.drawString(String.format("DISTANCE:    %.0fm / %.0fm", posZ, COURSE_LENGTH), 20, 115);
            }
            g2.drawString("W/S: Pitch UP/DOWN | A/D: Yaw LEFT/RIGHT | SPACE: Thrust | R: Restart", 20, HEIGHT - 30);
        }

        // Status Screens
        if (crashed) {
            drawOverlay(g2, new Color(200, 30, 30, 200), "MISSILE DESTROYED!", "Impacted Solid Barrier | Press R to Retry");
        } else if (targetHit) {
            drawOverlay(g2, new Color(10, 20, 30, 240), "TARGET ELIMINATED", 
                String.format("STATIC DETONATION COMPLETE | Flight Time: %.2fs | Press R to Launch New Missile", elapsedTime));
        }
    }

    private void renderMesh(Graphics2D g2, int centerX, int centerY, int focal) {
        int[][] projected = new int[customVertices.size()][2];

        for (int i = 0; i < customVertices.size(); i++) {
            Point3D p = customVertices.get(i);

            // Full 3D Rotation Matrix for 180° Flips
            double x1 = p.x * Math.cos(yaw) + p.z * Math.sin(yaw);
            double z1 = -p.x * Math.sin(yaw) + p.z * Math.cos(yaw);

            double y2 = p.y * Math.cos(pitch) - z1 * Math.sin(pitch);
            double z2 = p.y * Math.sin(pitch) + z1 * Math.cos(pitch);

            double renderZ = z2 + 3.0;
            double scale = focal / Math.max(0.2, renderZ);

            int sx, sy;
            if (gameState == 1) {
                sx = (int) (centerX + editorCamX + x1 * 220);
                sy = (int) (centerY + editorCamY + y2 * 220);
            } else {
                sx = (int) (centerX + x1 * scale);
                sy = (int) (centerY + y2 * scale);
            }

            projected[i][0] = sx;
            projected[i][1] = sy;

            if (gameState == 1) {
                g2.setColor(i == selectedVertexIndex ? Color.YELLOW : Color.CYAN);
                g2.fillOval(sx - 4, sy - 4, 8, 8);
            }
        }

        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(1.8f));
        for (Edge edge : customEdges) {
            if (edge.p1 < projected.length && edge.p2 < projected.length) {
                g2.drawLine(projected[edge.p1][0], projected[edge.p1][1], projected[edge.p2][0], projected[edge.p2][1]);
            }
        }

        if (keyThrust && projected.length > 0) {
            g2.setColor(Color.ORANGE);
            int lastIdx = projected.length - 1;
            g2.fillOval(projected[lastIdx][0] - 6, projected[lastIdx][1] - 6, 12, 12);
        }
        g2.setStroke(new BasicStroke(1.0f));
    }

    private void drawOverlay(Graphics2D g2, Color bgColor, String title, String subtitle) {
        g2.setColor(bgColor);
        g2.fillRect(0, 0, WIDTH, HEIGHT);
        g2.setColor(Color.GREEN);
        g2.setFont(new Font("Monospaced", Font.BOLD, 36));
        g2.drawString(title, WIDTH / 2 - 200, HEIGHT / 2 - 10);
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Monospaced", Font.PLAIN, 15));
        g2.drawString(subtitle, WIDTH / 2 - 340, HEIGHT / 2 + 35);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (gameState != 0 && !crashed && !targetHit) {
            elapsedTime = (System.currentTimeMillis() - startTime) / 1000.0;

            // Torque Control Vectoring
            double torque = 0.045;
            if (keyW) angVelPitch += torque;
            if (keyS) angVelPitch -= torque;
            if (keyA) angVelYaw -= torque;
            if (keyD) angVelYaw += torque;

            pitch += angVelPitch;
            yaw += angVelYaw;

            angVelPitch *= 0.82;
            angVelYaw *= 0.82;

            if (keyThrust) {
                double power = 0.012;
                velX += Math.sin(yaw) * Math.cos(pitch) * power;
                velY += -Math.sin(pitch) * power;
                velZ += Math.cos(yaw) * Math.cos(pitch) * power;
            }

            if (gameState != 1) {
                posX += velX;
                posY += velY;
                posZ += velZ;
            }

            if (gameState == 3) {
                if (posZ < 35 && Math.hypot(posX, posY) > 2.5) {
                    crashed = true;
                }

                for (CourseElement el : elements) {
                    if (Math.abs(el.z - posZ) < Math.max(0.3, velZ)) {
                        double dist = Math.hypot(posX - el.x, posY - el.y);
                        if (el.isPillar) {
                            if (dist < el.radius + 0.2) {
                                if (el.z >= COURSE_LENGTH) {
                                    // Static end screen state (missile is spent)
                                    targetHit = true;
                                    velX = 0; velY = 0; velZ = 0;
                                } else {
                                    crashed = true;
                                }
                            }
                        } else if (!el.passed && dist <= el.radius) {
                            el.passed = true;
                            checkpointsPassed++;
                        }
                    }
                }
            }
        }

        repaint();
    }

    // --- Mouse Listeners ---
    @Override
    public void mousePressed(MouseEvent e) {
        lastMouseX = e.getX();
        lastMouseY = e.getY();

        if (gameState == 1) {
            if (SwingUtilities.isRightMouseButton(e)) {
                double newX = (e.getX() - (WIDTH / 2.0 + editorCamX)) / 220.0;
                double newY = (e.getY() - (HEIGHT / 2.0 + editorCamY)) / 220.0;

                customVertices.add(new Point3D(newX, newY, 0.0));
                int newIndex = customVertices.size() - 1;

                if (selectedVertexIndex != -1) {
                    customEdges.add(new Edge(selectedVertexIndex, newIndex));
                }
                selectedVertexIndex = newIndex;
            } else if (SwingUtilities.isLeftMouseButton(e)) {
                selectedVertexIndex = findNearestVertex(e.getX(), e.getY());
            }
        }
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        int dx = e.getX() - lastMouseX;
        int dy = e.getY() - lastMouseY;

        if (gameState == 1) {
            if (keyR && SwingUtilities.isLeftMouseButton(e)) {
                yaw += dx * 0.01;
                pitch += dy * 0.01;
            } else if (SwingUtilities.isLeftMouseButton(e)) {
                editorCamX += dx;
                editorCamY += dy;
            }
        }

        lastMouseX = e.getX();
        lastMouseY = e.getY();
    }

    private int findNearestVertex(int mx, int my) {
        int centerX = WIDTH / 2 + (int) editorCamX;
        int centerY = HEIGHT / 2 + (int) editorCamY;
        int bestIdx = -1;
        double minDistance = 20.0;

        for (int i = 0; i < customVertices.size(); i++) {
            Point3D p = customVertices.get(i);
            int sx = (int) (centerX + p.x * 220);
            int sy = (int) (centerY + p.y * 220);
            double dist = Math.hypot(mx - sx, my - sy);
            if (dist < minDistance) {
                minDistance = dist;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    // --- Keyboard Handlers ---
    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();

        if (gameState == 0) {
            if (code == KeyEvent.VK_UP) {
                selectedMenuIndex = (selectedMenuIndex - 1 + menuOptions.length) % menuOptions.length;
            }
            if (code == KeyEvent.VK_DOWN) {
                selectedMenuIndex = (selectedMenuIndex + 1) % menuOptions.length;
            }
            if (code == KeyEvent.VK_ENTER) {
                if (selectedMenuIndex == 3) {
                    System.exit(0);
                } else {
                    gameState = selectedMenuIndex + 1;
                    initCourse();
                }
            }
        } else {
            if (code == KeyEvent.VK_ESCAPE) {
                gameState = 0;
            }
            if (code == KeyEvent.VK_W) keyW = true;
            if (code == KeyEvent.VK_S) keyS = true;
            if (code == KeyEvent.VK_A) keyA = true;
            if (code == KeyEvent.VK_D) keyD = true;
            if (code == KeyEvent.VK_R) keyR = true;
            if (code == KeyEvent.VK_SPACE || code == KeyEvent.VK_SHIFT) keyThrust = true;

            if (code == KeyEvent.VK_C && gameState == 1) {
                customVertices.clear();
                customEdges.clear();
                selectedVertexIndex = -1;
            }
            if (code == KeyEvent.VK_R && gameState != 1) {
                initCourse();
            }
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_W) keyW = false;
        if (code == KeyEvent.VK_S) keyS = false;
        if (code == KeyEvent.VK_A) keyA = false;
        if (code == KeyEvent.VK_D) keyD = false;
        if (code == KeyEvent.VK_R) keyR = false;
        if (code == KeyEvent.VK_SPACE || code == KeyEvent.VK_SHIFT) keyThrust = false;
    }

    @Override public void keyTyped(KeyEvent e) {}
    @Override public void mouseReleased(MouseEvent e) {}
    @Override public void mouseEntered(MouseEvent e) {}
    @Override public void mouseExited(MouseEvent e) {}
    @Override public void mouseClicked(MouseEvent e) {}
    @Override public void mouseMoved(MouseEvent e) {}

    public static void main(String[] args) {
        JFrame frame = new JFrame("Boomboomsim 3D");
        Boomboomsim gamePanel = new Boomboomsim();

        frame.add(gamePanel);
        frame.pack();
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null);
        frame.setResizable(false);
        frame.setVisible(true);
    }
}