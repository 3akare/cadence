package local.cadence;

import java.util.regex.Pattern;

// Final guard for every editor and clipboard write, including unedited speech.
// Preserve single hyphens in compounds, dates, phone numbers and URLs.
final class Output {
    private static final Pattern LONG=Pattern.compile(
        "(?i)[ \\t]*(?:[\\u2012-\\u2015\\u2e3a\\u2e3b\\u301c\\u3030\\ufe31\\ufe32\\ufe58]|"+
        "[-\\u2010\\u2011\\ufe63\\uff0d]{2,}|&(?:[mn]dash|#0*821[12]|#x0*201[34]);)[ \\t]*");
    static String clean(String text) {
        if (!LONG.matcher(text).find()) return text;
        return LONG.matcher(text).replaceAll(", ")
            .replaceAll("([,.;:!?])(?:, )+", "$1 ")
            .replaceAll("(?m)^, |, (?=[.!?,;:]|$)","");
    }
}
