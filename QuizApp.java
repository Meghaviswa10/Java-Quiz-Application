import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

public class QuizApp {

    public static void main(String[] args) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));

        Path questionsPath = Paths.get("questions.csv");
        QuestionBank bank = new QuestionBank(questionsPath);

        if (bank.size() == 0) {
            System.out.println("No questions found in questions.csv");
            return;
        }

        System.out.println("Loaded " + bank.size() + " questions.\n");

        List<String> categories = new ArrayList<>(bank.getCategories());
        Collections.sort(categories);
        System.out.println("Choose a category:");
        for (int i = 0; i < categories.size(); i++) {
            System.out.println((i + 1) + ") " + categories.get(i));
        }
        System.out.println((categories.size() + 1) + ") All");
        System.out.print("Enter choice number: ");
        int catChoice = safeInt(reader.readLine(), 1, categories.size() + 1);
        String chosenCategory = (catChoice == categories.size() + 1) ? "All" : categories.get(catChoice - 1);

        List<Question> pool = chosenCategory.equals("All")
                ? bank.allQuestions()
                : bank.questionsByCategory(chosenCategory);

        if (pool.isEmpty()) {
            System.out.println("No questions in selected category.");
            return;
        }

        System.out.println("\nSelected: " + chosenCategory + " (" + pool.size() + " questions available)");
        System.out.print("How many questions do you want? ");
        int count = safeInt(reader.readLine(), 1, pool.size());

        Collections.shuffle(pool);
        List<Question> quiz = new ArrayList<>(pool.subList(0, count));

        int score = 0;
        int qNum = 1;
        List<String> sessionReport = new ArrayList<>();
        sessionReport.add("id,correct(1/0),yourAnswer,correctAnswer");

        for (Question q : quiz) {
            System.out.println("\nQ" + (qNum++) + ": " + q.text + "  [" + q.category + " | " + q.difficulty + "]");
            System.out.println("A) " + q.optionA);
            System.out.println("B) " + q.optionB);
            System.out.println("C) " + q.optionC);
            System.out.println("D) " + q.optionD);

            String ans;
            while (true) {
                System.out.print("Your answer (A/B/C/D): ");
                ans = reader.readLine();
                if (ans == null) ans = "";
                ans = ans.trim().toUpperCase();
                if (ans.matches("[ABCD]")) break;
                System.out.println("Please enter A, B, C, or D.");
            }

            boolean correct = ans.equals(q.correctOption);
            if (correct) {
                System.out.println("✅ Correct!");
                score++;
            } else {
                System.out.println("❌ Wrong. Correct answer: " + q.correctOption);
            }
            sessionReport.add(q.id + "," + (correct ? "1" : "0") + "," + ans + "," + q.correctOption);
        }

        System.out.println("\n====================");
        System.out.println("Quiz finished! Score: " + score + "/" + count + " (" + percent(score, count) + "%)");
        System.out.println("====================");

        LeaderboardStore store = new LeaderboardStore(Paths.get("leaderboard.csv"));
        System.out.print("\nEnter your name for the leaderboard: ");
        String name = reader.readLine();
        if (name == null || name.trim().isEmpty()) name = "Anonymous";
        store.append(name.trim(), score, count);

        System.out.println("\nTop 5 Leaderboard:");
        List<LeaderboardEntry> top = store.topN(5);
        int rank = 1;
        for (LeaderboardEntry e : top) {
            System.out.printf("%d) %s - %d/%d (%.0f%%) - %s%n",
                    rank++, e.name, e.score, e.total, (100.0 * e.score / Math.max(1, e.total)), e.timestamp);
        }

        Path session = Paths.get("last_session_report.csv");
        Files.write(session, sessionReport, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        System.out.println("\nSaved session report to: " + session.toAbsolutePath());
        System.out.println("Done.");
    }

    private static int safeInt(String s, int min, int max) {
        int v;
        try { v = Integer.parseInt(s.trim()); } catch (Exception e) { v = min; }
        if (v < min) v = min;
        if (v > max) v = max;
        return v;
    }

    private static String percent(int score, int total) {
        return String.format("%.0f", (100.0 * score / Math.max(1, total)));
    }

    static class Question {
        String id, category, text, optionA, optionB, optionC, optionD, correctOption, difficulty;
        Question(String id, String category, String text, String a, String b, String c, String d, String correct, String difficulty) {
            this.id = id; this.category = category; this.text = text;
            this.optionA = a; this.optionB = b; this.optionC = c; this.optionD = d;
            this.correctOption = correct; this.difficulty = difficulty;
        }
    }

    static class QuestionBank {
        private final List<Question> questions = new ArrayList<>();

        QuestionBank(Path csvPath) throws IOException {
            if (!Files.exists(csvPath)) return;
            for (String line : Files.readAllLines(csvPath)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("id,")) continue;
                String[] p = trimmed.split(",", -1);
                if (p.length < 9) continue;
                questions.add(new Question(
                        p[0].trim(), p[1].trim(), p[2].trim(),
                        p[3].trim(), p[4].trim(), p[5].trim(), p[6].trim(),
                        p[7].trim().toUpperCase(), p[8].trim()
                ));
            }
        }

        int size() { return questions.size(); }

        List<Question> allQuestions() { return new ArrayList<>(questions); }

        Set<String> getCategories() {
            return questions.stream().map(q -> q.category)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }

        List<Question> questionsByCategory(String cat) {
            return questions.stream()
                    .filter(q -> q.category.equalsIgnoreCase(cat))
                    .collect(Collectors.toList());
        }
    }

    static class LeaderboardEntry {
        String name; int score; int total; String timestamp;
        LeaderboardEntry(String name, int score, int total, String timestamp) {
            this.name = name; this.score = score; this.total = total; this.timestamp = timestamp;
        }
    }

    static class LeaderboardStore {
        private final Path path;
        LeaderboardStore(Path path) { this.path = path; }

        void append(String name, int score, int total) throws IOException {
            if (!Files.exists(path)) {
                Files.write(path, Arrays.asList("name,score,total,timestamp"), StandardOpenOption.CREATE_NEW);
            }
            String ts = java.time.LocalDateTime.now().toString();
            String line = csvEscape(name) + "," + score + "," + total + "," + ts;
            Files.write(path, Arrays.asList(line), StandardOpenOption.APPEND);
        }

        List<LeaderboardEntry> topN(int n) throws IOException {
            if (!Files.exists(path)) return Collections.emptyList();
            List<String> lines = Files.readAllLines(path);
            List<LeaderboardEntry> list = new ArrayList<>();
            for (int i = 1; i < lines.size(); i++) {
                String[] p = lines.get(i).split(",", -1);
                if (p.length < 4) continue;
                try {
                    String name = csvUnescape(p[0]);
                    int score = Integer.parseInt(p[1].trim());
                    int total = Integer.parseInt(p[2].trim());
                    String ts = p[3].trim();
                    list.add(new LeaderboardEntry(name, score, total, ts));
                } catch (Exception ignored) {}
            }
            list.sort((a, b) -> {
                double pa = (a.total == 0 ? 0 : (double) a.score / a.total);
                double pb = (b.total == 0 ? 0 : (double) b.score / b.total);
                return Double.compare(pb, pa); // descending by percentage
            });
            return list.size() > n ? list.subList(0, n) : list;
        }

        private static String csvEscape(String s) {
            if (s.contains(",") || s.contains("\"")) {
                s = s.replace("\"", "\"\"");
                return "\"" + s + "\"";
            }
            return s;
        }

        private static String csvUnescape(String s) {
            s = s.trim();
            if (s.startsWith("\"") && s.endsWith("\"")) {
                s = s.substring(1, s.length() - 1).replace("\"\"", "\"");
            }
            return s;
        }
    }
}
