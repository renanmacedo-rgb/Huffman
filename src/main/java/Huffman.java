import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Scanner;
import java.util.TreeMap;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xslf.usermodel.*;

public class Huffman {
    private static final int MAGIC_HUFF = 0x48554646;

    static class Node {
        int caractere;
        long frequencia;
        int menorCaractere;
        Node esquerda;
        Node direita;

        Node(int caractere, long frequencia) {
            this.caractere = caractere;
            this.frequencia = frequencia;
            this.menorCaractere = caractere;
        }

        Node(Node esquerda, Node direita) {
            this.caractere = -1;
            this.frequencia = esquerda.frequencia + direita.frequencia;
            this.esquerda = esquerda;
            this.direita = direita;
            this.menorCaractere = Math.min(esquerda.menorCaractere, direita.menorCaractere);
        }

        boolean ehFolha() {
            return esquerda == null && direita == null;
        }
    }

    public static String extrairTexto(String caminho) throws Exception {
        File arquivo = new File(caminho);

        if (!arquivo.exists() || !arquivo.isFile()) {
            throw new IOException("Arquivo não encontrado: " + caminho);
        }

        int ponto = arquivo.getName().lastIndexOf('.');
        if (ponto < 0) {
            throw new IllegalArgumentException("O arquivo tem extensão inválida");
        }

        String extensao = arquivo.getName().substring(ponto + 1).toLowerCase();

        switch (extensao) {
            case "pdf":
                try (PDDocument documento = Loader.loadPDF(arquivo)) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    return stripper.getText(documento);
                }

            case "docx":
                try (FileInputStream entrada = new FileInputStream(arquivo);
                     XWPFDocument documento = new XWPFDocument(entrada);
                     XWPFWordExtractor extractor = new XWPFWordExtractor(documento)) {
                    return extractor.getText();
                }

            case "pptx":
                try (FileInputStream entrada = new FileInputStream(arquivo);
                     XMLSlideShow apresentacao = new XMLSlideShow(entrada)) {
                    StringBuilder texto = new StringBuilder();

                    for (XSLFSlide slide : apresentacao.getSlides()) {
                        texto.append("\n--- SLIDE ---\n");
                        for (XSLFShape forma : slide.getShapes()) {
                            extrairForma(forma, texto);
                        }
                    }
                    return texto.toString();
                }

            default:
                throw new IllegalArgumentException("Formato não suportado: " + extensao);
        }
    }

    private static void extrairForma(XSLFShape forma, StringBuilder texto) {
        if (forma instanceof XSLFTextShape) {
            texto.append(((XSLFTextShape) forma).getText()).append("\n");

        } else if (forma instanceof XSLFTable) {
            XSLFTable tabela = (XSLFTable) forma;
            for (XSLFTableRow linha : tabela.getRows()) {
                for (XSLFTableCell celula : linha.getCells()) {
                    texto.append(celula.getText()).append(" ");
                }
                texto.append("\n");
            }

        } else if (forma instanceof XSLFGroupShape) {
            XSLFGroupShape grupo = (XSLFGroupShape) forma;
            for (XSLFShape interna : grupo.getShapes()) {
                extrairForma(interna, texto);
            }
        }
    }

    public static Map<Integer, Long> calcularFrequencia(String texto) {
        Map<Integer, Long> frequencias = new TreeMap<>();
        texto.codePoints().forEach(caractere -> frequencias.merge(caractere, 1L, Long::sum));
        return frequencias;
    }

    public static Node construirArvore(Map<Integer, Long> frequencias) {
        PriorityQueue<Node> fila = new PriorityQueue<>(Comparator.comparingLong((Node n) -> n.frequencia).thenComparingInt(n -> n.menorCaractere));

        for (Map.Entry<Integer, Long> entrada : frequencias.entrySet()) {
            fila.add(new Node(entrada.getKey(), entrada.getValue()));
        }

        while (fila.size() > 1) {
            Node esquerda = fila.poll();
            Node direita = fila.poll();
            fila.add(new Node(esquerda, direita));
        }

        return fila.poll();
    }

    public static void gerarCodigos(Node no, String codigo, Map<Integer, String> codigos) {
        if (no == null) {
            return;
        }

        if (no.ehFolha()) {
            codigos.put(no.caractere, codigo.isEmpty() ? "0" : codigo);
            return;
        }

        gerarCodigos(no.esquerda, codigo + "0", codigos);
        gerarCodigos(no.direita, codigo + "1", codigos);
    }

    public static String codificar(String texto, Map<Integer, String> codigos) {
        StringBuilder resultado = new StringBuilder();
        texto.codePoints().forEach(caractere -> resultado.append(codigos.get(caractere)));
        return resultado.toString();
    }

    public static String decodificar(String bits, Node raiz) throws IOException {
        if (raiz == null) {
            if (bits.isEmpty()) {
                return "";
            }
            throw new IOException("Árvore de Huffman inexistente.");
        }

        StringBuilder resultado = new StringBuilder();

        if (raiz.ehFolha()) {
            for (int i = 0; i < bits.length(); i++) {
                if (bits.charAt(i) != '0') {
                    throw new IOException("Sequência de bits inválida para uma árvore com um único caractere.");
                }
                resultado.appendCodePoint(raiz.caractere);
            }
            return resultado.toString();
        }

        Node atual = raiz;
        for (int i = 0; i < bits.length(); i++) {
            char bit = bits.charAt(i);
            if (bit == '0') {
                atual = atual.esquerda;
            } else if (bit == '1') {
                atual = atual.direita;
            } else {
                throw new IOException("A sequência contém um caractere diferente de 0 e 1.");
            }

            if (atual == null) {
                throw new IOException("Sequência de bits inválida para a árvore de Huffman.");
            }

            if (atual.ehFolha()) {
                resultado.appendCodePoint(atual.caractere);
                atual = raiz;
            }
        }

        if (atual != raiz) {
            throw new IOException("A sequência de bits terminou no meio de um código.");
        }

        return resultado.toString();
    }

    public static String representarCaractere(int c) {
        switch (c) {
            case 32: return "[ESPAÇO]";
            case 10: return "[QUEBRA DE LINHA]";
            case 13: return "[ENTER]";
            case 9:  return "[TAB]";
            default: return "'" + new String(Character.toChars(c)) + "'";
        }
    }

    public static String salvarArquivoComprimido(String caminhoOriginal, Map<Integer, Long> frequencias, String bits) throws IOException {

        File arquivoOriginal = new File(caminhoOriginal);
        String nome = arquivoOriginal.getName();
        int ponto = nome.lastIndexOf('.');
        if (ponto > 0) {
            nome = nome.substring(0, ponto);
        }

        File diretorio = arquivoOriginal.getAbsoluteFile().getParentFile();
        File arquivoComprimido = new File(diretorio, nome + ".huff");

        try (DataOutputStream saida = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(arquivoComprimido)))) {

            saida.writeInt(MAGIC_HUFF);
            saida.writeInt(frequencias.size());

            for (Map.Entry<Integer, Long> entrada : frequencias.entrySet()) {
                saida.writeInt(entrada.getKey());
                saida.writeLong(entrada.getValue());
            }

            saida.writeLong(bits.length());

            int acumulador = 0;
            int quantidadeBits = 0;

            for (int i = 0; i < bits.length(); i++) {
                char bit = bits.charAt(i);
                if (bit != '0' && bit != '1') {
                    throw new IOException("A codificação gerou um bit inválido.");
                }

                acumulador = (acumulador << 1) | (bit - '0');
                quantidadeBits++;

                if (quantidadeBits == 8) {
                    saida.writeByte(acumulador);
                    acumulador = 0;
                    quantidadeBits = 0;
                }
            }

            if (quantidadeBits > 0) {
                acumulador <<= (8 - quantidadeBits);
                saida.writeByte(acumulador);
            }
        }

        return arquivoComprimido.getAbsolutePath();
    }

    public static String decodificarArquivoComprimido(String caminhoComprimido) throws IOException {

        File arquivo = new File(caminhoComprimido);
        if (!arquivo.exists() || !arquivo.isFile()) {
            throw new IOException("Arquivo .huff não encontrado: " + caminhoComprimido);
        }

        try (DataInputStream entrada = new DataInputStream(
                new BufferedInputStream(new FileInputStream(arquivo)))) {

            int identificador = entrada.readInt();
            if (identificador != MAGIC_HUFF) {
                throw new IOException("O arquivo não possui um cabeçalho Huffman válido.");
            }

            int quantidadeCaracteres = entrada.readInt();
            if (quantidadeCaracteres <= 0 || quantidadeCaracteres > Character.MAX_CODE_POINT + 1) {
                throw new IOException("Quantidade de caracteres inválida no arquivo .huff.");
            }

            Map<Integer, Long> frequencias = new TreeMap<>();
            long totalCaracteres = 0;

            for (int i = 0; i < quantidadeCaracteres; i++) {
                int caractere = entrada.readInt();
                long frequencia = entrada.readLong();

                if (!Character.isValidCodePoint(caractere) || frequencia <= 0) {
                    throw new IOException("Frequência ou caractere inválido no arquivo .huff.");
                }
                if (frequencias.put(caractere, frequencia) != null) {
                    throw new IOException("O arquivo .huff contém caracteres repetidos no cabeçalho.");
                }

                try {
                    totalCaracteres = Math.addExact(totalCaracteres, frequencia);
                } catch (ArithmeticException e) {
                    throw new IOException("Frequências excedem o limite suportado.", e);
                }
            }

            long quantidadeBits = entrada.readLong();
            if (quantidadeBits < 0) {
                throw new IOException("Tamanho da sequência de bits inválido.");
            }

            Node raiz = construirArvore(frequencias);
            if (raiz == null) {
                throw new IOException("Não foi possível reconstruir a árvore de Huffman.");
            }

            StringBuilder texto = new StringBuilder();
            Node atual = raiz;
            long caracteresDecodificados = 0;
            int byteAtual = 0;

            for (long i = 0; i < quantidadeBits; i++) {
                if (i % 8 == 0) {
                    byteAtual = entrada.readUnsignedByte();
                }

                int deslocamento = 7 - (int) (i % 8);
                int bit = (byteAtual >>> deslocamento) & 1;

                if (raiz.ehFolha()) {
                    if (bit != 0) {
                        throw new IOException("Bits inválidos para uma árvore com um único caractere.");
                    }
                    texto.appendCodePoint(raiz.caractere);
                    caracteresDecodificados++;
                } else {
                    atual = (bit == 0) ? atual.esquerda : atual.direita;
                    if (atual == null) {
                        throw new IOException("Sequência de bits inválida no arquivo .huff.");
                    }

                    if (atual.ehFolha()) {
                        texto.appendCodePoint(atual.caractere);
                        caracteresDecodificados++;
                        atual = raiz;
                    }
                }

                if (caracteresDecodificados > totalCaracteres) {
                    throw new IOException("O arquivo contém mais caracteres decodificados que o esperado.");
                }
            }

            if (!raiz.ehFolha() && atual != raiz) {
                throw new IOException("O arquivo terminou no meio de um código Huffman.");
            }

            if (caracteresDecodificados != totalCaracteres) {
                throw new IOException("Quantidade de caracteres decodificados não corresponde ao cabeçalho.");
            }

            if (!calcularFrequencia(texto.toString()).equals(frequencias)) {
                throw new IOException("A validação das frequências falhou. O arquivo pode estar corrompido.");
            }

            if (entrada.read() != -1) {
                throw new IOException("O arquivo .huff contém dados extras ou está fora do formato esperado.");
            }

            return texto.toString();
        } catch (java.io.EOFException e) {
            throw new IOException("O arquivo .huff está incompleto ou corrompido.", e);
        }
    }

    public static String salvarArquivoDecodificado(String caminhoComprimido, String textoDecodificado) throws IOException {

        File arquivoComprimido = new File(caminhoComprimido);
        String nome = arquivoComprimido.getName();
        int ponto = nome.lastIndexOf('.');
        if (ponto > 0) {
            nome = nome.substring(0, ponto);
        }

        File diretorio = arquivoComprimido.getAbsoluteFile().getParentFile();
        File arquivoDecodificado = new File(diretorio, nome + "_decodificado.txt");

        Files.writeString(arquivoDecodificado.toPath(), textoDecodificado, StandardCharsets.UTF_8);

        return arquivoDecodificado.getAbsolutePath();
    }

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println("1 - Codificar arquivo");
            System.out.println("2 - Decodificar arquivo");
            System.out.print("Escolha uma opção: ");
            String opcao = scanner.nextLine().trim();

            if ("2".equals(opcao)) {
                System.out.print("\nDigite o nome do arquivo: ");
                String nomeArquivoHuff = scanner.nextLine().trim();
                String caminhoHuff = System.getProperty("user.dir") + File.separator + nomeArquivoHuff;

                String textoDecodificado = decodificarArquivoComprimido(caminhoHuff);
                String caminhoDecodificado = salvarArquivoDecodificado(caminhoHuff, textoDecodificado);

                System.out.println("\n===== ARQUIVO DECODIFICADO =====");
                System.out.println("Arquivo recuperado: " + caminhoDecodificado);
                System.out.println("Texto recuperado salvo.");
                System.out.println("\n===== TEXTO RECUPERADO =====");
                System.out.println(textoDecodificado);
                return;

            } else if (!"1".equals(opcao)) {
                System.out.println("Opção inválida. Escolha 1 ou 2.");
                return;
            }

            System.out.print("\nDigite o nome do arquivo: ");
            String nomeArquivo = scanner.nextLine().trim();

            String caminho = System.getProperty("user.dir") + File.separator + nomeArquivo;

            String texto = extrairTexto(caminho);
            if (texto.isEmpty()) {
                System.out.println("\nO arquivo não possui texto extraível.");
                return;
            }

            System.out.println("\nArquivo lido com sucesso!");
            System.out.println("\n===== TEXTO EXTRAÍDO =====");
            System.out.println(texto);

            Map<Integer, Long> frequencias = calcularFrequencia(texto);
            System.out.println("\n===== FREQUÊNCIA DOS CARACTERES =====");
            for (Map.Entry<Integer, Long> entrada : frequencias.entrySet()) {
                System.out.printf("%-25s Frequência: %d%n",
                        representarCaractere(entrada.getKey()),
                        entrada.getValue());
            }

            Node raiz = construirArvore(frequencias);
            Map<Integer, String> codigos = new TreeMap<>();
            gerarCodigos(raiz, "", codigos);

            System.out.println("\n===== CÓDIGOS DE HUFFMAN =====");
            for (Map.Entry<Integer, String> entrada : codigos.entrySet()) {
                System.out.printf("%-25s Código: %s%n",
                        representarCaractere(entrada.getKey()),
                        entrada.getValue());
            }

            String bits = codificar(texto, codigos);
            String caminhoComprimido = salvarArquivoComprimido(caminho, frequencias, bits);
            File arquivoComprimido = new File(caminhoComprimido);

            System.out.println("\n===== ARQUIVO COMPRIMIDO =====");
            System.out.println("Arquivo gerado: " + caminhoComprimido);
            System.out.println("Tamanho: " + arquivoComprimido.length() + " bytes");

            System.out.println("\n===== TEXTO CODIFICADO =====");
            int limite = Math.min(bits.length(), 500);
            System.out.println(bits.substring(0, limite));
            if (bits.length() > limite) {
                System.out.println("... (exibição limitada aos primeiros 500 bits)");
            }

            String textoDecodificado = decodificarArquivoComprimido(caminhoComprimido);
            String caminhoDecodificado = salvarArquivoDecodificado(caminhoComprimido, textoDecodificado);

            System.out.println("\n===== ARQUIVO DECODIFICADO =====");
            System.out.println("Arquivo recuperado: " + caminhoDecodificado);
            System.out.println("Texto recuperado salvo.");

            System.out.println("\n===== VERIFICAÇÃO =====");
            boolean correto = texto.equals(textoDecodificado);
            System.out.println("Decodificação correta: " + correto);
            long tamanhoTextoOriginalBytes = texto.getBytes(StandardCharsets.UTF_8).length;
            long tamanhoTextoOriginalBits = tamanhoTextoOriginalBytes * 8L;
            long tamanhoBitsCodificados = bits.length();
            long tamanhoArquivoComprimidoBytes = arquivoComprimido.length();

            double taxaTeorica = tamanhoTextoOriginalBits == 0 ? 0.0 : (1.0 - (double) tamanhoBitsCodificados / tamanhoTextoOriginalBits) * 100.0;

            double taxaReal = tamanhoTextoOriginalBytes == 0 ? 0.0 : (1.0 - (double) tamanhoArquivoComprimidoBytes / tamanhoTextoOriginalBytes) * 100.0;

            System.out.println("\n===== RESULTADOS =====");
            System.out.println("Caracteres distintos: " + frequencias.size());
            System.out.println("Quantidade de caracteres: " + texto.codePointCount(0, texto.length()));
            System.out.println("Tamanho do texto extraído em UTF-8: " + tamanhoTextoOriginalBytes + " bytes (" + tamanhoTextoOriginalBits + " bits)");
            System.out.println("Tamanho da sequência codificada: " + tamanhoBitsCodificados + " bits");
            System.out.println("Tamanho total do arquivo .huff: " + tamanhoArquivoComprimidoBytes + " bytes");
            System.out.printf("Redução teórica considerando apenas os bits: %.2f%%%n", taxaTeorica);
            System.out.printf("Redução real considerando o arquivo .huff completo: %.2f%%%n", taxaReal);

            if (!correto) {
                System.out.println("ATENÇÃO: o texto recuperado é diferente do texto original.");
            }

        } catch (Exception e) {
            System.out.println("Erro: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
