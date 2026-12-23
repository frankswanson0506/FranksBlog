package com.myblog.myblog.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 本地确定性 embedding（classroom sandbox，provider-flexible）：
 * 字符 1/2/3-gram + signed hashing trick → 256 维 L2 归一化向量。
 * 优点：零外部服务、零额外 key、完全可复跑；余弦相似度 = 点积。
 * 中文按字切 n-gram 天然有效，英文按字符同样可比对。
 * 注意：这是词面/字面相似度而非深度语义，所以 Case C 用相似度阈值 + grounded prompt 双保险。
 */
@Component
public class LocalEmbedder implements EmbeddingProvider {

    public static final int DIM = 256;
    private static final int[] NGRAMS = {1, 2, 3};

    public List<Double> embed(String text) {
        double[] v = new double[DIM];
        String s = normalize(text);
        for (int n : NGRAMS) {
            for (int i = 0; i + n <= s.length(); i++) {
                String gram = s.substring(i, i + n);
                int h = gram.hashCode();
                int idx = Math.floorMod(h, DIM);
                int sign = (h & 0x80000000) != 0 ? -1 : 1; // signed hashing 降冲突
                v[idx] += sign;
            }
        }
        double norm = 0.0;
        for (double x : v) norm += x * x;
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < DIM; i++) v[i] /= norm;
        }
        List<Double> out = new ArrayList<>(DIM);
        for (double x : v) out.add(x);
        return out;
    }

    @Override
    public double cosine(List<Double> a, List<Double> b) {
        if (a == null || b == null || a.size() != b.size()) return 0.0;
        double dot = 0.0;
        for (int i = 0; i < a.size(); i++) dot += a.get(i) * b.get(i);
        return dot; // 已 L2 归一化
    }

    @Override
    public String name() {
        return "local-hash-ngram-256";
    }

    /** 去掉空白与常见标点，统一小写；保留中英文与数字。 */
    private String normalize(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int cp = 0; cp < text.length(); ) {
            int ch = text.codePointAt(cp);
            cp += Character.charCount(ch);
            if (Character.isWhitespace(ch) || Character.isISOControl(ch)) continue;
            if (isPunctuation(ch)) continue;
            sb.appendCodePoint(Character.toLowerCase(ch));
        }
        return sb.toString();
    }

    private boolean isPunctuation(int ch) {
        return (ch < 128 && !Character.isLetterOrDigit(ch))
                || "，。！？、；：（）《》“”‘’【】—…·,.!?;:()[]{}\"'".indexOf(ch) >= 0;
    }
}
