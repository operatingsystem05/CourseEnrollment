import java.io.*;
import java.sql.*;
import java.util.*;

public class Main
{
    public static void main(String[] args)
    {
        Scanner scanner = new Scanner(System.in);
        Properties props = new Properties();
        String filePath = "src" + File.separator + "config.properties";

        try (FileInputStream fis = new FileInputStream(filePath))
        {
            props.load(fis);
        } catch (IOException e) {
            System.out.println("Could not read config file: " + e.getMessage());
            return;
        }

        String url = props.getProperty("db.url");
        String user = props.getProperty("db.user");
        String password = props.getProperty("db.password");

        try (Connection conn = DriverManager.getConnection(url, user, password))
        {
            System.out.println("Connection successful!");

            while (true) {
                System.out.println("\n--- Course Enrollment App ---");
                System.out.println("1. List all courses");
                System.out.println("2. List available courses");
                System.out.println("3. Show students enrolled in a course");
                System.out.println("4. Enroll a student in a course");
                System.out.println("5. Exit");
                System.out.print("Choose an option: ");

                String choice = scanner.nextLine();

                switch (choice) {
                    case "1":
                        showCourses(conn);
                        break;

                    case "2":
                        showAvailableCourses(conn);
                        break;

                    case "3":
                        showCourses(conn);
                        System.out.print("Enter course ID to see enrolled students: ");
                        int courseIdForStudents = Integer.parseInt(scanner.nextLine());
                        showStudentsInCourse(conn, courseIdForStudents);
                        break;

                    case "4":
                        showStudents(conn);
                        System.out.print("Enter student ID: ");
                        int studentId = Integer.parseInt(scanner.nextLine());

                        showAvailableCourses(conn);
                        System.out.print("Enter course ID to enroll in: ");
                        int courseId = Integer.parseInt(scanner.nextLine());

                        enrollStudent(conn, studentId, courseId);
                        break;

                    case "5":
                        System.out.println("Exiting...");
                        scanner.close();
                        return;

                    default:
                        System.out.println("Invalid option. Enter 1-5.");
                }
            }

        } catch (SQLException e) {
            System.out.println("Connection failed: " + e.getMessage());
        }
    }

    private static void showCourses(Connection conn) throws SQLException
    {
        String sql = "SELECT id, title, capacity FROM courses ORDER BY capacity DESC";
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql))
        {
            System.out.println("Courses:");
            while (rs.next()) {
                int id = rs.getInt("id");
                String title = rs.getString("title");
                int capacity = rs.getInt("capacity");
                System.out.println(id + ": " + title + " (capacity: " + capacity + ")");
            }
        }
    }

    private static void showAvailableCourses(Connection conn) throws SQLException
    {
        String query = """
                    SELECT c.id, c.title, c.capacity, COUNT(e.student_id) AS enrolled_count
                    FROM courses c
                    LEFT JOIN enrollments e ON c.id = e.course_id
                    GROUP BY c.id, c.title, c.capacity
                    HAVING COUNT(e.student_id) < c.capacity
                    ORDER BY (c.capacity - COUNT(e.student_id)) DESC
                """;

        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(query))
        {
            System.out.println("Available courses:");
            while (rs.next())
            {
                int id = rs.getInt("id");
                String title = rs.getString("title");
                int capacity = rs.getInt("capacity");
                int enrolled = rs.getInt("enrolled_count");
                System.out.println(id + ": " + title + " (spots left: " + (capacity - enrolled) + ")");
            }
        }
    }

    private static void showStudents(Connection conn) throws SQLException
    {
        String sql = "SELECT id, name FROM students ORDER BY id";
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql))
        {
            System.out.println("Students:");
            while (rs.next())
            {
                System.out.println(rs.getInt("id") + ": " + rs.getString("name"));
            }
        }
    }

    private static void showStudentsInCourse(Connection conn, int courseId) throws SQLException
    {
        String query = """
                    SELECT s.id, s.name
                    FROM students s
                    JOIN enrollments e ON s.id = e.student_id
                    WHERE e.course_id = ?
                    ORDER BY s.id
                """;
        try (PreparedStatement ps = conn.prepareStatement(query))
        {
            ps.setInt(1, courseId);
            ResultSet rs = ps.executeQuery();
            System.out.println("Students enrolled in course " + courseId + ":");
            boolean hasStudents = false;
            while (rs.next())
            {
                hasStudents = true;
                System.out.println(rs.getInt("id") + ": " + rs.getString("name"));
            }
            if (!hasStudents)
            {
                System.out.println("No students enrolled yet.");
            }
        }
    }

    private static void enrollStudent(Connection conn, int studentId, int courseId) throws SQLException
    {
        // Check if student is already enrolled
        String checkQuery = "SELECT 1 FROM enrollments WHERE student_id = ? AND course_id = ?";
        try (PreparedStatement psCheck = conn.prepareStatement(checkQuery))
        {
            psCheck.setInt(1, studentId);
            psCheck.setInt(2, courseId);
            ResultSet rsCheck = psCheck.executeQuery();
            if (rsCheck.next())
            {
                System.out.println("Student is already enrolled in this course.");
                return;
            }
        }

        // Check course capacity
        String capacityQuery = "SELECT capacity FROM courses WHERE id = ?";
        try (PreparedStatement psCapacity = conn.prepareStatement(capacityQuery))
        {
            psCapacity.setInt(1, courseId);
            ResultSet rs = psCapacity.executeQuery();

            if (!rs.next())
            {
                System.out.println("Course not found.");
                return;
            }

            int capacity = rs.getInt("capacity");
            String countQuery = "SELECT COUNT(*) AS enrolled_count FROM enrollments WHERE course_id = ?";

            try (PreparedStatement psCount = conn.prepareStatement(countQuery))
            {
                psCount.setInt(1, courseId);
                ResultSet rsCount = psCount.executeQuery();
                rsCount.next();
                int enrolledCount = rsCount.getInt("enrolled_count");

                if (enrolledCount >= capacity)
                {
                    System.out.println("Course is full. Cannot enroll student.");
                    return;
                }
            }

            // Enroll student
            String enrollQuery = "INSERT INTO enrollments(student_id, course_id) VALUES (?, ?)";
            try (PreparedStatement psEnroll = conn.prepareStatement(enrollQuery))
            {
                psEnroll.setInt(1, studentId);
                psEnroll.setInt(2, courseId);
                psEnroll.executeUpdate();
            }

            System.out.println("Student enrolled successfully!");
        }
    }
}