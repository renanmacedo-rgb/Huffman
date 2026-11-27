
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;

import org.apache.poi.xslf.usermodel.*;

public class Huffman {

    // Representa um nó da árvore de Huffman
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
            this.frequencia =
                    esquerda.frequencia + direita.frequencia;

            this.esquerda = esquerda;
            this.direita = direita;

            this.menorCaractere = Math.min(
                    esquerda.menorCaractere,
                    direita.menorCaractere
            );
        }

        boolean ehFolha() {
            return esquerda == null && direita == null;
        }
    }

    // Extrai texto de um arquivo PDF, DOCX ou PPTX
    public static String extrairTexto(String caminho)
            throws Exception {

        File arquivo = new File(caminho);

        if (!arquivo.exists()) {
            throw new IOException("Arquivo não encontrado!");
        }

        String extensao = caminho.substring(
                caminho.lastIndexOf('.') + 1
        ).toLowerCase();

        switch (extensao) {

            case "pdf":

                try (PDDocument documento =
                             Loader.loadPDF(arquivo)) {

                    PDFTextStripper stripper =
                            new PDFTextStripper();

                    return stripper.getText(documento);
                }

            case "docx":

                try (FileInputStream entrada =
                             new FileInputStream(arquivo);

                     XWPFDocument documento =
                             new XWPFDocument(entrada);

                     XWPFWordExtractor extractor =
                             new XWPFWordExtractor(documento)) {

                    return extractor.getText();
                }

            case "pptx":

                try (FileInputStream entrada =
                             new FileInputStream(arquivo);

                     XMLSlideShow apresentacao =
                             new XMLSlideShow(entrada)) {

                    StringBuilder texto = new StringBuilder();

                    for (XSLFSlide slide :
                            apresentacao.getSlides()) {

                        texto.append("\n--- SLIDE ---\n");

                        for (XSLFShape forma :
                                slide.getShapes()) {

                            extrairForma(forma, texto);
                        }
                    }

                    return texto.toString();
                }

            default:
                throw new IllegalArgumentException(
                        "Formato não suportado: " + extensao
                );
        }
    }

    // Extrai textos das formas e grupos de formas do PPTX
    private static void extrairForma(
            XSLFShape forma,
            StringBuilder texto) {

        if (forma instanceof XSLFTextShape) {

            texto.append(
                    ((XSLFTextShape) forma).getText()
            ).append("\n");

        } else if (forma instanceof XSLFTable) {

            XSLFTable tabela = (XSLFTable) forma;

            for (XSLFTableRow linha : tabela.getRows()) {
                for (XSLFTableCell celula :
                        linha.getCells()) {

                    texto.append(celula.getText())
                            .append(" ");
                }

                texto.append("\n");
            }

        } else if (forma instanceof XSLFGroupShape) {

            XSLFGroupShape grupo =
                    (XSLFGroupShape) forma;

            for (XSLFShape interna : grupo.getShapes()) {
                extrairForma(interna, texto);
            }
        }
    }

    // Calcula a frequência dos caracteres
    public static Map<Integer, Long> calcularFrequencia(
            String texto) {

        Map<Integer, Long> frequencias = new TreeMap<>();

        texto.codePoints().forEach(caractere ->
                frequencias.merge(
                        caractere, 1L, Long::sum
                )
        );

        return frequencias;
    }

    // Constrói a árvore de Huffman
    public static Node construirArvore(
            Map<Integer, Long> frequencias) {

        PriorityQueue<Node> fila = new PriorityQueue<>(
                Comparator.comparingLong(
                        (Node n) -> n.frequencia
                ).thenComparingInt(
                        n -> n.menorCaractere
                )
        );

        for (Map.Entry<Integer, Long> entrada :
                frequencias.entrySet()) {

            fila.add(new Node(
                    entrada.getKey(),
                    entrada.getValue()
            ));
        }

        while (fila.size() > 1) {

            Node esquerda = fila.poll();
            Node direita = fila.poll();

            Node pai = new Node(esquerda, direita);

            fila.add(pai);
        }

        return fila.poll();
    }

    // Gera os códigos binários
    public static void gerarCodigos(
            Node no,
            String codigo,
            Map<Integer, String> codigos) {

        if (no == null) {
            return;
        }

        if (no.ehFolha()) {

            // Caso exista somente um caractere
            if (codigo.isEmpty()) {
                codigo = "0";
            }

            codigos.put(no.caractere, codigo);

            return;
        }

        gerarCodigos(
                no.esquerda,
                codigo + "0",
                codigos
        );

        gerarCodigos(
                no.direita,
                codigo + "1",
                codigos
        );
    }

    // Codifica o texto utilizando os códigos de Huffman
    public static String codificar(
            String texto,
            Map<Integer, String> codigos) {

        StringBuilder resultado = new StringBuilder();

        texto.codePoints().forEach(caractere ->
                resultado.append(codigos.get(caractere))
        );

        return resultado.toString();
    }

    // Decodifica a sequência de bits
    public static String decodificar(
            String bits,
            Node raiz) {

        if (raiz == null) {
            return "";
        }

        // Árvore com apenas um caractere
        if (raiz.ehFolha()) {
            return new String(
                    Character.toChars(raiz.caractere)
            ).repeat(bits.length());
        }

        StringBuilder resultado = new StringBuilder();

        Node atual = raiz;

        for (char bit : bits.toCharArray()) {

            if (bit == '0') {
                atual = atual.esquerda;
            } else {
                atual = atual.direita;
            }

            if (atual.ehFolha()) {

                resultado.append(
                        Character.toChars(atual.caractere)
                );

                atual = raiz;
            }
        }

        return resultado.toString();
    }

    // Exibe caracteres de maneira legível
    public static String representarCaractere(int c) {

        switch (c) {
            case 32: return "[ESPAÇO]";
            case 10: return "[QUEBRA DE LINHA]";
            case 13: return "[ENTER]";
            case 9:  return "[TAB]";
            default:
                return "'" + new String(
                        Character.toChars(c)
                ) + "'";
        }
    }

    // Método principal
    public static void main(String[] args) {

        try {

            Scanner scanner = new Scanner(System.in);

            System.out.println("================================");
            System.out.println("     ALGORITMO DE HUFFMAN");
            System.out.println("================================");

            System.out.print("\nDigite o nome do arquivo: ");

            String nomeArquivo = scanner.nextLine().trim();

            // Procura o arquivo na pasta raiz do projeto
            String caminho = System.getProperty("user.dir")
                    + File.separator + nomeArquivo;

            // 1. Extrair texto
            String texto = extrairTexto(caminho);

            if (texto.isEmpty()) {
                System.out.println(
                        "\nO arquivo não possui texto extraível."
                );
                return;
            }

            System.out.println(
                    "\nArquivo lido com sucesso!"
            );

            System.out.println("\n===== TEXTO EXTRAÍDO =====");

            System.out.println(texto);

            // 2. Calcular frequências
            Map<Integer, Long> frequencias =
                    calcularFrequencia(texto);

            System.out.println(
                    "\n===== FREQUÊNCIA DOS CARACTERES ====="
            );

            for (Map.Entry<Integer, Long> entrada :
                    frequencias.entrySet()) {

                System.out.printf(
                        "%-25s Frequência: %d%n",
                        representarCaractere(
                                entrada.getKey()
                        ),
                        entrada.getValue()
                );
            }

            // 3. Construir árvore
            Node raiz = construirArvore(frequencias);

            // 4. Gerar códigos
            Map<Integer, String> codigos = new TreeMap<>();

            gerarCodigos(raiz, "", codigos);

            System.out.println(
                    "\n===== CÓDIGOS DE HUFFMAN ====="
            );

            for (Map.Entry<Integer, String> entrada :
                    codigos.entrySet()) {

                System.out.printf(
                        "%-25s Código: %s%n",
                        representarCaractere(
                                entrada.getKey()
                        ),
                        entrada.getValue()
                );
            }

            // 5. Codificar
            String bits = codificar(texto, codigos);

            System.out.println(
                    "\n===== TEXTO CODIFICADO ====="
            );

            // Evita imprimir milhões de bits no terminal
            int limite = Math.min(bits.length(), 500);

            System.out.println(
                    bits.substring(0, limite)
            );

            if (bits.length() > limite) {
                System.out.println(
                        "... (exibição limitada a 500 bits)"
                );
            }

            // 6. Decodificar
            String textoDecodificado =
                    decodificar(bits, raiz);

            System.out.println(
                    "\n===== VERIFICAÇÃO ====="
            );

            System.out.println(
                    "Decodificação correta: " +
                            texto.equals(textoDecodificado)
            );

            // 7. Calcular resultados
            long tamanhoOriginal =
                    texto.getBytes(
                            StandardCharsets.UTF_8
                    ).length * 8L;

            long tamanhoCodificado = bits.length();

            double taxaCompressao =
                    (1.0 - (double) tamanhoCodificado /
                            tamanhoOriginal) * 100;

            System.out.println(
                    "\n===== RESULTADOS ====="
            );

            System.out.println(
                    "Caracteres distintos: " +
                            frequencias.size()
            );

            System.out.println(
                    "Quantidade de caracteres: " +
                            texto.codePointCount(0, texto.length())
            );

            System.out.println(
                    "Tamanho original: " +
                            tamanhoOriginal + " bits"
            );

            System.out.println(
                    "Tamanho codificado: " +
                            tamanhoCodificado + " bits"
            );

            System.out.printf(
                    "Taxa de compressão: %.2f%%%n",
                    taxaCompressao
            );

            System.out.println(
                    "================================"
            );

        } catch (Exception e) {

            System.out.println(
                    "Erro: " + e.getMessage()
            );

            e.printStackTrace();
        }
    }
}
