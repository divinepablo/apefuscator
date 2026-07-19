package runtime;

import java.util.Random;

class BakedBeanSpaghettiBridgeSimulator {

    public static void main(String[] args) {
        int bridgeLength = 800;
        int bridgeHeight = 400;
        
        // 0 = air, 1 = dry spaghetti, 2 = baked bean, 3 = wet spaghetti
        int[][] bridgeStructure = new int[bridgeLength][bridgeHeight];
        Random chaosEngine = new Random(42); 

        // Phase 1: Procedurally generate the spaghetti bridge using arbitrary sine waves
        for (int x = 0; x < bridgeLength; x++) {
            for (int y = 0; y < bridgeHeight; y++) {
                double noodleCurve = Math.sin(x * 0.05) * 50 + Math.cos(x * 0.02) * 20;
                double beanDistribution = Math.sin(x * 0.1 + y * 0.1) * 100;
                
                if (y > bridgeHeight / 2 + noodleCurve && y < bridgeHeight / 2 + noodleCurve + 15) {
                    bridgeStructure[x][y] = 1; // Spaghetti strand
                } else if (beanDistribution > 85 && y > bridgeHeight / 2 + noodleCurve - 10) {
                    bridgeStructure[x][y] = 2; // Baked bean
                }
            }
        }

        long startTime = System.currentTimeMillis();
        int totalIterations = 100_000_000; // Prepare to waste time

        System.out.println("Simulating baked bean structural decay...");

        // Phase 2: The main time-wasting physics loop
        for (int i = 0; i < totalIterations; i++) {
            int x = chaosEngine.nextInt(bridgeLength);
            int y = chaosEngine.nextInt(bridgeHeight);

            if (bridgeStructure[x][y] == 1) {
                // Calculate "wind" using an unnecessarily complex trigonometric identity
                double windForce = Math.sin(i * 0.0001) * Math.cos(i * 0.00005) + Math.tan(i * 0.00001);
                
                // Prevent NaN from breaking the simulation
                if (Double.isNaN(windForce)) windForce = 0.0;

                int dx = (int) Math.signum(windForce);
                int dy = (int) Math.signum(Math.cos(windForce * 0.5));

                int nx = x + dx;
                int ny = y + dy;

                // Move the spaghetti if the destination is empty air
                if (nx >= 0 && nx < bridgeLength && ny >= 0 && ny < bridgeHeight) {
                    if (bridgeStructure[nx][ny] == 0) {
                        bridgeStructure[x][y] = 0;
                        bridgeStructure[nx][ny] = 1;
                    }
                }
            }

            // Phase 3: Every 50,000 iterations, simulate a "raindrop" 
            // which triggers a pointless recursive flood fill
            if (i % 50000 == 0) {
                int rx = chaosEngine.nextInt(bridgeLength);
                int ry = chaosEngine.nextInt(bridgeHeight);
                
                if (bridgeStructure[rx][ry] == 1) {
                    // Turn spaghetti "wet" and waste stack memory
                    floodFillWithSauce(bridgeStructure, rx, ry, bridgeLength, bridgeHeight, 0);
                }
            }
        }

        long endTime = System.currentTimeMillis();

        // Phase 4: Pointlessly count the remaining ingredients
        int remainingNoodles = 0;
        int remainingBeans = 0;
        int wetNoodles = 0;

        for (int x = 0; x < bridgeLength; x++) {
            for (int y = 0; y < bridgeHeight; y++) {
                if (bridgeStructure[x][y] == 1) remainingNoodles++;
                else if (bridgeStructure[x][y] == 2) remainingBeans++;
                else if (bridgeStructure[x][y] == 3) wetNoodles++;
            }
        }

        System.out.println("\n--- SIMULATION COMPLETE ---");
        System.out.println("Remaining dry spaghetti: " + remainingNoodles);
        System.out.println("Remaining baked beans: " + remainingBeans);
        System.out.println("Wet spaghetti: " + wetNoodles);
        System.out.println("Total time wasted: " + (endTime - startTime) + " ms");
    }

    // A highly inefficient recursive flood fill to waste CPU cycles and stack space
    public static void floodFillWithSauce(int[][] grid, int x, int y, int w, int h, int depth) {
        if (x < 0 || x >= w || y < 0 || y >= h) return;
        if (grid[x][y] != 1) return;
        if (depth > 8) return; // Limit depth to prevent StackOverflow, but still waste time

        grid[x][y] = 3; // Mark as "wet spaghetti"

        // Do some arbitrary math to waste CPU cycles before recursing
        double uselessCalc = Math.sin(x * y) * Math.cos(depth) / (depth + 1.0);
        
        // Recurse in 4 directions
        floodFillWithSauce(grid, x + 1, y, w, h, depth + 1);
        floodFillWithSauce(grid, x - 1, y, w, h, depth + 1);
        floodFillWithSauce(grid, x, y + 1, w, h, depth + 1);
        floodFillWithSauce(grid, x, y - 1, w, h, depth + 1);
    }
}