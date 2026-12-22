import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiFunction;

public class Main {
    public static final List<Boolean> DATA_MASK = List.of(
            true, true, true, true, true, true, true, true,
            true, true, true, true
    );
    public static final int FEATURE_COUNT = (int) DATA_MASK.stream().filter(d -> d).count();
    public static final int ITERATIONS = 10000;
    public static final Double MIN_DELTA = 0.00001d;
    public static final Double SPEED = 0.00005d;
    public static final Double TEST_SPLIT_FACTOR = 0.33;
    public static final Random RNG = new Random(42);
    public static final double EPSILON = 0.01;

    public static final boolean ASYNC = true;

    public static final boolean LOGGING = true;
    public static List<Double> log = new ArrayList<>(ITERATIONS);

    public static List<Double> readData(File file) { // Needs trailing /n to read properly
        List<Double> out = new ArrayList<>();
        List<Character> cache = new ArrayList<>();
        int maskPointer = 0;
        try (RandomAccessFile channel = new RandomAccessFile(file, "r");){
        for (int i = 0; i < channel.length(); i++) {
            cache.add( (char) channel.readByte());
            if (cache.getLast() == '\n' || cache.getLast() == ';') {
                if (DATA_MASK.get(maskPointer)) {
                    maskPointer++;
                    if (maskPointer > DATA_MASK.size()-1) maskPointer = 0;
                    cache.removeLast();
                    if (cache.getLast() == 'M') out.add(0.0);
                        else if (cache.getLast() == 'B') out.add(1.0);
                     else {
                        String k = "";
                        for (Character r: cache) {k = k.concat(r.toString());}
                        out.add(Double.parseDouble(k));
                     }
                    if (!cache.isEmpty()) cache.clear();
                } else {
                    maskPointer++;
                    if (maskPointer > DATA_MASK.size()-1) maskPointer = 0;
                    cache.clear();
                }
            }
        }
        } catch (IOException e) {
            System.out.println(e.getMessage());
        }
        return out;
    }

    public static double costCalc(BiFunction<List<Double>, List<Double>, Double> function, Entry in, List<Double> theta) {
            if (in.y() == 1) {
                return leakyLogPos(sigFunc(function.apply(in.x(),theta)));
            } else {
                return leakyLogNeg(sigFunc(function.apply(in.x(),theta)));
            }
    }
    public static double costFunctionAsync (BiFunction<List<Double>, List<Double>, Double> function,
                                       List<Double> theta, List<Entry> entries) {
        double sum = 0.0d;
        List<Double> result = entries.parallelStream().map(d -> costCalc(function,d,theta)).toList();
        for(Double i: result) {
            sum+= i;
        }
        return sum/entries.size();
    }
    public static double costFunction (BiFunction<List<Double>, List<Double>, Double> function,
                                      List<Double> theta, List<List<Double>> x, List<Double> y) {

        double sum = 0.0d;

        Iterator<Double> yIter = y.iterator();
        for (List<Double> i: x) {
            if (yIter.next() == 1) {
                sum += leakyLogPos(sigFunc(function.apply(i,theta)));
            } else {
                sum += leakyLogNeg(sigFunc(function.apply(i,theta)));
            }
        }
        return (sum / x.size());
    }

    public static List<Double> getDelta(List<Double> thetaIn, Double epsilon,
                                 List<List<Double>> x, List<Double> y) {
        List<Double> gradient = new ArrayList<>(thetaIn.size());
        List<Double> theta = new ArrayList<>(thetaIn);
        for (int i = 0; i < theta.size(); i++) {
            theta.set(i, theta.get(i)+epsilon);
            double costPlus = costFunction(LinFunction, theta, x, y);
            theta.set(i, theta.get(i)-epsilon*2);
            double costMinus = costFunction(LinFunction, theta, x, y);
            theta.set(i ,theta.get(i)+epsilon);
            gradient.add(SPEED* ((costPlus-costMinus)/ (2*epsilon)));
        }
        return gradient;
    }
    public static List<Double> getDeltaAsync(List<Double> thetaIn, Double epsilon,
                                             List<Entry> entries) {
        List<Double> gradient = new ArrayList<>(thetaIn.size());
        List<Double> theta = new ArrayList<>(thetaIn);
        log.add(costFunctionAsync(LinFunction, theta, entries));
        for (int i = 0; i < theta.size(); i++) {
            theta.set(i, theta.get(i)+epsilon);
            double costPlus = costFunctionAsync(LinFunction, theta, entries);
            theta.set(i, theta.get(i)-epsilon*2);
            double costMinus = costFunctionAsync(LinFunction, theta, entries);
            theta.set(i ,theta.get(i)+epsilon);
            gradient.add(SPEED* ((costPlus-costMinus)/ (2*epsilon)));
        }
        return gradient;
    }

    public static Double lengthManhattan(List<Double> vector) {
        double sum = 0.0f;
        for (Double i: vector) {
            sum += (double) Math.pow(i, 2);
        }
        return (double) Math.sqrt(sum);
    }

    public static BiFunction<List<Double>, List<Double>, Double> LinFunction = (x,t) -> {
    double out = 0.0f;
    for (int i = 0; i < x.size(); i++) {
        out += x.get(i) * t.get(i);
    }
    return out;
};

    public static double sigFunc(double in) {
        return in >= 0 ? Math.exp(in)/(1.0+Math.exp(in)) :  1.0/(1.0+Math.exp(-in));
    }

    public static double leakyLogPos(Double in) {
        return  (1/Math.max(in,1e-15))*0.3-0.3;

    }
    public static double leakyLogNeg(Double in) {
        return  -(1/((Math.max(in,1e-15))-1))*0.3-0.3;
    }
//    public static double leakyLogPos(Double in) {
//        return -Math.log(Math.max(in,1e-15));
//    }
//    public static double leakyLogNeg(Double in) {
//        return -Math.log(1 - Math.max(in,1e-15));
//    }



    public static void main(String[] args) {
        double start = System.currentTimeMillis();
        List<Double> dataRed = readData(new File("winequality-white.csv"));
        List<Double> dataWhite = readData(new File("winequality-red.csv"));

        List<List<Double>> x = new ArrayList<>((int)((dataWhite.size()+dataRed.size())/ Math.pow(TEST_SPLIT_FACTOR,-1)));
        List<Double> y = new ArrayList<>((int)((dataWhite.size()+dataRed.size())/ Math.pow(TEST_SPLIT_FACTOR,-1)));
        List<List<Double>> xTest = new ArrayList<>( (int) ((dataWhite.size()+dataRed.size())/TEST_SPLIT_FACTOR));
        List<Double> yTest = new ArrayList<>((int) ((dataWhite.size()+dataRed.size())/TEST_SPLIT_FACTOR));
        List<Entry> entries = new ArrayList<>(); // Entries for async

        // IDEALLY it should be List<List> of x and List<List> of y as both are lists of vectors
        // 1 step size for every true in mask
        // Separating data into sets

        {
            for(int i = 0; i < dataWhite.size(); i+= FEATURE_COUNT) {
                List<Double> temp = new ArrayList<>(FEATURE_COUNT);
                for (int g = 0; g < FEATURE_COUNT; g++) {
                    temp.add(dataWhite.get(g+i));
                }
                if (RNG.nextDouble() > TEST_SPLIT_FACTOR) {
                    x.add(temp);
                    y.add(1.0);
                } else {
                    xTest.add(temp);
                    yTest.add(1.0);
                }
            }
            dataWhite.clear();
            for(int i = 0; i < dataRed.size(); i+= FEATURE_COUNT) {
                List<Double> temp = new ArrayList<>(FEATURE_COUNT);
                for (int g = 0; g < FEATURE_COUNT; g++) {
                    temp.add(dataRed.get(g+i));
                }
                if (RNG.nextDouble() > TEST_SPLIT_FACTOR) {
                    x.add(temp);
                    y.add(0.0);
                } else {
                    xTest.add(temp);
                    yTest.add(0.0);
                }
            }
            dataRed.clear();
            if (ASYNC) {
                Iterator<Double> yIter = y.iterator();
                for (List<Double> i : x) {
                    entries.add(new Entry(i, yIter.next()));
                }
            }
        }



        System.out.println("Entries in set: " + x.size());
        System.out.println("Entries in test set: " + xTest.size());

        List<Double> theta = new ArrayList<>(Collections.nCopies(FEATURE_COUNT, 0.0));
        System.out.println("Cost: " + costFunction(LinFunction,theta, x, y));
        System.out.print("Thetas("+theta.size() + " total): ");
        System.out.println(theta);

        double delta = Double.MAX_VALUE;
        int iteration = 0;
        double bias = 0.0;

        while (iteration < ITERATIONS && delta > MIN_DELTA) {
            List<Double> gradient;
            if (!ASYNC) {
                gradient = getDelta(theta, EPSILON, x, y);
                if (LOGGING) log.add(costFunction(LinFunction, theta, x, y));
            }
            else {
                gradient = getDeltaAsync(theta, EPSILON, entries);
                if (LOGGING) log.add(costFunctionAsync(LinFunction, theta, entries));
            }
            for (int i = 0; i < FEATURE_COUNT; i++) {
                theta.set(i, theta.get(i) - gradient.get(i));
            }


            if (LOGGING && iteration % 100 == 0) {
                System.out.println("Loss at epoch "+ iteration + ": " + log.getLast());
            }
            iteration++;


//            Batch gradient method
//            double[] dw = new double[FEATURE_COUNT];
//            double db = 0.0;
//
//            Iterator<Double> yIter = y.iterator();
//            for (List<Double> i: x) {
//
//                double error = sigFunc(LinFunction.apply(i,theta) + bias) - yIter.next();
//
//                // Accumulate gradients
//                for (int j = 0; j < FEATURE_COUNT; j++) {
//                    dw[j] += error * i.get(j);
//                }
//
//                db += error;
//            }
//
//            // Update weights
//            for (int j = 0; j < FEATURE_COUNT; j++) {
//                theta.set(j, (theta.get(j) - SPEED * dw[j] / x.size()));
//            }
//            bias -= SPEED * db / x.size();
        }
        System.out.println("Runtime: " + (System.currentTimeMillis() - start)/1000);
        System.out.println("Iterations: " + iteration);
        System.out.println("Theta: " + theta);
        System.out.println("Loss: " + costFunction(LinFunction, theta, x, y));

        // Tests
        Iterator<Double> yIter = yTest.iterator();
        int pos = 0, neg = 0, falseNeg = 0, falsePos = 0;
        for (List<Double> i: xTest) {
            double j = (int) Math.round(yIter.next());
            if (j == 0) pos++; else neg++;
            int a = (int) Math.round(sigFunc(LinFunction.apply(i, theta)));
            if (a != j) {
                if (j == 1.0) falseNeg++;
                else falsePos++;
            }
        }
        double precision = (double) (pos - falsePos) /pos;
        double recall = (double) (pos - falsePos) /((pos-falsePos)+falseNeg);
        System.out.println("Positives: " + pos);
        System.out.println("Negatives: " + neg);
        System.out.println("False positives: " + falsePos);
        System.out.println("False negatives: " + falseNeg);
        System.out.println("Accuracy: " + (double) (pos+neg-falseNeg-falsePos)/(pos+neg));
        System.out.println("Precision: " + precision);
        System.out.println("Recall: " + recall);
        System.out.println("F1: " + 2*(precision*recall)/(precision+recall));

        // Write
        if (LOGGING) {
        try {
            File toWrite = new File("out.txt");
            if (toWrite.exists()) toWrite.delete();
            toWrite.createNewFile();
            for (Double i : log) {
                try (FileWriter writer = new FileWriter(toWrite, true);
                ) {
                    if (log.getLast() == i) writer.write(i.toString());
                    else writer.write(i.toString() + ',');
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    } }
}