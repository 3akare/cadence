package local.cadence;

public class DraftTest {
    public static void main(String[] args) {
        String story="Um, I waited in line. I waited in line. The package is broken. I need a refund by Friday.";
        for (String command:new String[]{"Summarise all my ranting.","summarize my rant!", "Could you sum up what I just said?", "Cadence, please summarize that for me."}) {
            Draft d=new Draft(story+" "+command,true);
            assert d.requested && d.original.equals(story);
            assert d.current().contains("refund") && d.current().length()<story.length();
            assert !d.quickInsert(true,false);
            d.edited=false;
            assert d.current().equals(story);
        }
        Draft normal=new Draft("Summarize this for tomorrow. Bring the book.",true);
        assert !normal.requested && normal.quickInsert(true,false);
        assert !normal.quickInsert(false,false) && !normal.quickInsert(true,true);
        assert !new Draft("Hola. Summarize that.",false).requested;
        assert new Draft("Summarize my rant.",true).current().isEmpty();
        assert !new Draft("I wrote a summary of my rant.",true).requested;
        Draft points=new Draft("Buy milk, call Sarah, and send the report. Turn it into a list.",true);
        assert points.current().equals("• Buy milk\n• Call Sarah\n• Send the report.");
        Draft letters=new Draft("Walk. Run. Swim. Make it a lettered list.",true);
        assert letters.current().equals("A. Walk.\nB. Run.\nC. Swim.");
        Draft fix=new Draft("Copy and correct the grammar.",true);
        assert fix.mode==Draft.Mode.GRAMMAR && fix.original.isEmpty() && !fix.quickInsert(true,false);
        assert new Draft("she dont have teh tickets",fix.mode).current().equals("She doesn't have the tickets.");
        assert new Draft("we was late. i is sorry. fix my grammar",true).current().equals("We were late. I am sorry.");
        assert new Draft("Um, I like, uh, this idea.",Draft.Mode.GRAMMAR).current().equals("I like this idea.");
        assert new Draft("I like apples, pears and plums.",Draft.Mode.GRAMMAR).current().equals("I like apples, pears and plums.");
        assert new Draft("Um",Draft.Mode.GRAMMAR).current().equals("Um");
        for (String dash:new String[]{"\u2013","\u2014","\u2015","\u2e3a","\u2e3b","\ufe58","--","&mdash;","&#8211;"}) {
            String safe=Output.clean("A "+dash+" B");
            assert safe.equals("A, B") : safe;
            assert Output.clean(safe).equals(safe);
        }
        assert Output.clean("part-time 2026-04-15").equals("part-time 2026-04-15");
        System.out.println("Draft checks passed");
    }
}
