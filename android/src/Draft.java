package local.cadence;

import java.util.*;
import java.util.regex.*;

// Commands apply only to finished English speech. Selection is read only for
// standalone editing commands or when the user explicitly requests a tool.
final class Draft {
    enum Mode {
        TEXT("Full text"), SUMMARY("Summary"), BULLETS("Bullets"),
        LETTERS("A, B, C"), GRAMMAR("Grammar");
        final String label;
        Mode(String label) { this.label=label; }
    }
    private static final String PREFIX="(?i)(?:^|[\\s,;.!?])(?:hey cadence[,. ]+|cadence[,. ]+)?"+
        "(?:(?:can|could|would) you[ ,]+)?(?:please[ ,]+)?";
    private static final String END="(?: for me)?(?:[, ]+please)?[.!?,… ]*$";
    private static final Pattern SUMMARY=Pattern.compile(PREFIX+
        "(?:summari[sz]e|sum up|give me a summary of)\\s+"+
        "(?:all (?:of )?(?:my ranting|that|this)|(?:my |this |the )?(?:rant(?:ing)?|rambling|message|dictation)|"+
        "(?:everything |what )i (?:just )?said|that|this|it|what i just told you|(?:the )?selected text)"+END);
    private static final Pattern LIST=Pattern.compile(PREFIX+
        "(?:(?:turn|make|put|format|convert) (?:it|this|that|these|the selected text)(?: into| in| as)? |make )"+
        "(?:a |an )?(?:(letterr?ed|alphabetical|bulleted|bullet point|bullet) )?(?:list|bullet points)"+END);
    private static final Pattern GRAMMAR=Pattern.compile(PREFIX+
        "(?:copy(?: (?:it|this|that|the selected text))? and )?(?:correct|fix|check|clean up) "+
        "(?:(?:the|my|its|this) )?(?:grammar(?: (?:of|in) (?:this|it|that|the selected text))?|selected text)"+
        "(?: and copy(?: it)?)?"+END);
    private static final Pattern KEY=Pattern.compile(
        "(?i)\\b(?:need|must|should|want|please|plan|decided|decision|problem|because|deadline|by|instead|actually|tomorrow|next|important|broken|failed|refund|cancel|cannot|never|don't|won't|not|\\d+)\\b");
    private static final Set<String> STOP=new HashSet<>(Arrays.asList(
        "that this have just like about with what really very there from then they been your will know some think thing also going when would could right well anyway basically literally".split(" ")));
    final String original, transformed;
    final Mode mode;
    final boolean requested;
    boolean edited;

    Draft(String text,boolean english) {
        String raw=text.trim();
        Mode found=Mode.TEXT;
        if (english) {
            Matcher command=SUMMARY.matcher(raw);
            if (command.find()) found=Mode.SUMMARY;
            else if ((command=LIST.matcher(raw)).find()) {
                String kind=command.group(1);
                found=kind!=null && kind.matches("(?i)letterr?ed|alphabetical")?Mode.LETTERS:Mode.BULLETS;
            } else if ((command=GRAMMAR.matcher(raw)).find()) found=Mode.GRAMMAR;
            if (found!=Mode.TEXT) {
                int end=command.start();
                if (end<raw.length() && ".!?".indexOf(raw.charAt(end))>=0) end++;
                boolean comma=raw.substring(0,end).trim().endsWith(",") || (end<raw.length() && ",;".indexOf(raw.charAt(end))>=0);
                raw=raw.substring(0,end).trim().replaceAll("[,;]+$","");
                if (comma && !raw.isEmpty() && found==Mode.SUMMARY) raw+=".";
            }
        }
        requested=found!=Mode.TEXT;
        mode=english && !requested ? Mode.SUMMARY : found;
        original=raw;
        transformed=transform(original,mode);
        edited=requested;
    }
    Draft(String selection,Mode tool) {
        requested=edited=true;
        mode=tool;
        original=selection;
        transformed=transform(selection,tool);
    }
    String current() { return edited ? transformed : original; }
    boolean canSwitch() { return !original.equals(transformed); }
    boolean quickInsert(boolean explicitDone,boolean review) {
        return explicitDone && !review && !requested && !original.isEmpty();
    }
    private static String transform(String source,Mode mode) {
        if (source.trim().isEmpty()) return "";
        switch (mode) {
            case SUMMARY: return extract(source);
            case BULLETS: case LETTERS: return list(source,mode==Mode.LETTERS);
            case GRAMMAR: return grammar(source);
            default: return source;
        }
    }
    private static String list(String source,boolean letters) {
        StringJoiner out=new StringJoiner("\n");
        String[] items=source.split("(?i)\\s*(?:\\r?\\n|;|(?<=[.!?])\\s+|\\bnext item\\b)\\s*");
        if (items.length==1) items=source.split("(?i),\\s*(?:and\\s+)?|\\s+and\\s+");
        int i=0;
        for (String part:items) {
            String value=part.trim().replaceFirst("(?i)^(?:[-•]|first|second|third|finally|and)[, ]+","");
            if (value.isEmpty()) continue;
            int n=++i;
            String label="";
            while(n>0) { n--; label=(char)('A'+n%26)+label; n/=26; }
            out.add((letters?label+". ":"• ")+Character.toUpperCase(value.charAt(0))+value.substring(1));
        }
        return out.length()==0?source:out.toString();
    }
    // Deliberately conservative, local English edits. Preview before applying.
    private static String grammar(String text) {
        // Only drop isolated hesitation sounds. Keep meaningful words such
        // as "like", and preserve the full text for comparison.
        String clean=text.trim().replaceAll("(?i)(?:^|,?[ \\t]+)(?:um+|uh+|erm+)(?=[, \\t]|$),?"," ").trim();
        if (clean.isEmpty()) return text;
        String s=clean.replaceAll("[ \\t]+"," ").replaceAll(" +([,.;?!])","$1")
            .replaceAll("(?i)\\bi\\b","I").replaceAll("(?i)\\bim\\b","I'm")
            .replaceAll("(?i)\\b(don|doesn|didn|isn|aren|wasn|weren|couldn|wouldn|shouldn|haven|hasn|can)t\\b","$1't")
            .replaceAll("(?i)\\b(he|she|it) (?:are|am)\\b","$1 is")
            .replaceAll("(?i)\\b(he|she|it) have\\b","$1 has")
            .replaceAll("(?i)\\b(he|she|it) don't\\b","$1 doesn't")
            .replaceAll("(?i)\\b(we|they|you) is\\b","$1 are")
            .replaceAll("(?i)\\b(we|they|you) was\\b","$1 were")
            .replaceAll("(?i)\\b(we|they|you|I) has\\b","$1 have")
            .replaceAll("(?i)\\bI (?:is|are)\\b","I am")
            .replaceAll("(?i)\\b(could|would|should) of\\b","$1 have")
            .replaceAll("(?i)\\b(the|a|I|we|to|and) +\\1\\b","$1")
            .replaceAll("(?i)\\bteh\\b","the").replaceAll("(?i)\\bgramma[fr]\\b","grammar");
        StringBuilder result=new StringBuilder(s);
        boolean cap=true;
        for (int i=0;i<result.length();i++) {
            char c=result.charAt(i);
            if (cap && Character.isLetter(c)) result.setCharAt(i,Character.toUpperCase(c));
            if (Character.isLetterOrDigit(c)) cap=false;
            if (c=='\n'||(".!?".indexOf(c)>=0 && i+1<s.length() && Character.isWhitespace(s.charAt(i+1)))) cap=true;
        }
        if (Character.isLetterOrDigit(s.charAt(s.length()-1))) result.append('.');
        return result.toString();
    }

    // Extractive summary. Keep key sentences in speech order and discount repetition.
    private static String extract(String source) {
        List<String> lines=new ArrayList<>();
        List<Set<String>> features=new ArrayList<>();
        Map<String,Integer> freq=new HashMap<>();
        Set<String> seen=new HashSet<>();
        for (String part:source.split("(?<=[.!?…])\\s+|\\n+|;\\s+")) {
            String line=part.trim().replaceFirst("(?i)^(?:(?:um+|uh+|you know|basically|anyway|i mean)[, ]+)+","");
            String lower=line.toLowerCase(Locale.ROOT);
            if (line.isEmpty() || !seen.add(lower.replaceAll("[^\\p{L}\\p{N}]+"," " ).trim())) continue;
            Set<String> words=new HashSet<>();
            for (String word:lower.split("[^\\p{L}\\p{N}]+"))
                if (word.length()>3 && !STOP.contains(word)) words.add(word);
            for (String word:words) freq.put(word,freq.getOrDefault(word,0)+1);
            lines.add(line);
            features.add(words);
        }
        if (lines.size()<2) return lines.isEmpty()?source:lines.get(0);
        int count=Math.min(4,(lines.size()+2)/3);
        SortedSet<Integer> chosen=new TreeSet<>();
        Set<String> used=new HashSet<>();
        while (chosen.size()<count) {
            int best=-1;
            double top=Double.NEGATIVE_INFINITY;
            for (int i=0;i<lines.size();i++) {
                if (chosen.contains(i)) continue;
                String line=lines.get(i);
                Set<String> words=features.get(i);
                double score=0;
                for (String w:words) score+=used.contains(w)?-1:Math.min(3,freq.get(w));
                score/=Math.sqrt(1+words.size());
                if (KEY.matcher(line).find()) score+=3;
                if (i==lines.size()-1) score+=0.8;
                if (i==0) score+=0.4;
                if (score>top) { best=i; top=score; }
            }
            chosen.add(best);
            used.addAll(features.get(best));
        }
        StringJoiner out=new StringJoiner(" ");
        for (int i:chosen) out.add(lines.get(i));
        return out.toString();
    }
}
