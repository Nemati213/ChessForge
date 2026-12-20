import java.io.*;

public class Main {
    public static void main(String[] args) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder("C:\\Tools\\stockfish\\stockfish-windows-x86-64-universal.exe");
        Process process = builder.start();

        var writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream()));
        var reader = new BufferedReader(new InputStreamReader(process.getInputStream()));

        writer.write("uci");
        writer.newLine();
        writer.flush();

        while(true){
            String line = reader.readLine();
            if(line == null) {
                throw new RuntimeException();
            }
            if(line.equals("uciok")){
                break;
            }
            System.out.println(line);
        }

        writer.write("isready\n");
        writer.flush();
        System.out.println(reader.readLine());

        writer.write("quit\n");
        writer.flush();
        process.waitFor();

    }
}
