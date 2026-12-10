package docs;

import io.quarkiverse.roq.testing.RoqAndRoll;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.when;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Validates that the Roq site generates without errors and that the generated
 * pages contain what they should: source snippets included via
 * {@code {snippet:insert(...)}}, page links rewritten to URLs, images with
 * root-path-safe relative paths, and the sitemap/search index in place.
 */
@QuarkusTest
@RoqAndRoll
public class RoqSiteTest {

    @Test
    public void siteGeneratesWithoutErrors() {
        // Site generation and template validation happen during test setup:
        // if this test runs, every page rendered without Qute errors.
    }

    @Test
    public void homepageRenders() {
        when().get("/").then().statusCode(200)
                .body(containsString("Quarkus LangChain4j Workshop"));
    }

    @Test
    public void wholeFileSnippetsAreIncluded() {
        when().get("/section-1/step-01/").then().statusCode(200)
                .body(containsString("@RegisterAiService"));
    }

    @Test
    public void taggedSnippetsAreIncluded() {
        // extracted between the -8<- [start:easy-rag] / [end:easy-rag] markers
        when().get("/section-1/step-05/").then().statusCode(200)
                .body(containsString("quarkus-langchain4j-easy-rag"));
    }

    @Test
    public void lineRangeSnippetsAreIncluded() {
        // extracted from step-05 pom.xml and application.properties
        when().get("/section-3/step-05/").then().statusCode(200)
                .body(containsString("&lt;artifactId&gt;quarkus-langchain4j-testing-evaluation-junit5&lt;/artifactId&gt;"))
                .body(containsString("&lt;include&gt;**/TripPlanInvariantStrategyTest.java&lt;/include&gt;"))
                .body(containsString("&lt;id&gt;evals&lt;/id&gt;"))
                .body(containsString("&lt;artifactId&gt;quarkus-langfuse&lt;/artifactId&gt;"))
                .body(containsString("&lt;artifactId&gt;jackson-dataformat-yaml&lt;/artifactId&gt;"))
                .body(containsString("quarkus.langchain4j.openai.judgeModel.chat-model.model-name=gpt-5.4-nano"))
                .body(containsString("%dev.quarkus.observability.enabled=false"))
                .body(containsString("%evals.quarkus.langfuse.public-key=quarkus"));
        // extracted from step-06 pom.xml and application.properties
        when().get("/section-3/step-06/").then().statusCode(200)
                .body(containsString("quarkus-flow-bom"))
                .body(containsString("quarkus-flow-messaging"))
                .body(containsString("quarkus.flow.messaging.defaults-enabled=true"))
                .body(containsString("auto.offset.reset=earliest"));
        // extracted from step-07 application.properties and TripPlanStore.java lines 3-39
        when().get("/section-3/step-07/").then().statusCode(200)
                .body(containsString("quarkus.datasource.db-kind=postgresql"))
                .body(containsString("quarkus.flow.persistence.auto-restore=true"))
                .body(containsString("import java.time.Duration;"));
    }

    @Test
    public void pageLinksAreRewrittenToUrls() {
        when().get("/section-1/step-01/").then().statusCode(200)
                .body(containsString("href=\"../step-02/\""));
    }

    @Test
    public void imagesUseRelativePaths() {
        // absolute /images/... paths would break under the GitHub Pages root path
        when().get("/section-1/step-01/").then().statusCode(200)
                .body(containsString("src=\"../../images/"));
        when().get("/section-3/step-00/").then().statusCode(200)
                .body(containsString("src=\"../../images/section-3-trip-form.png\""))
                .body(not(containsString("![Trip planner form")));
        when().get("/section-3/step-01/").then().statusCode(200)
                .body(containsString("src=\"../../images/section-3-planning.png\""))
                .body(not(containsString("![Planning your trip")));
    }

    @Test
    public void conclusionPagesInviteReadersToStarTheRepository() {
        for (String page : new String[] { "/conclusion/", "/section-2/conclusion/", "/section-3/conclusion/" }) {
            when().get(page).then().statusCode(200)
                    .body(containsString("star the repository on GitHub"));
        }
    }

    @Test
    public void headerComesFromTheQuarkusTheme() {
        // the quarkus-website-theme layout with the Quarkus logo, without the
        // quarkus.io menu
        when().get("/").then().statusCode(200)
                .body(containsString("class=\"nav-wrapper\""))
                .body(containsString("id=\"main-nav\""))
                .body(containsString("class=\"project-logo\""))
                .body(not(containsString("id=\"menu\"")));
    }

    @Test
    public void headerShowsTheWorkshopNameAndActions() {
        // one header: Quarkus logo, workshop name, search, repository links,
        // colour toggle
        when().get("/").then().statusCode(200)
                .body(containsString("class=\"workshop-header-title\""))
                .body(containsString("Building Agentic AI Systems with Java: Quarkus LangChain4j Workshop"))
                .body(containsString("search-trigger-input"))
                .body(containsString("data-gh=\"stars\""))
                .body(containsString("data-gh=\"forks\""))
                .body(containsString("id=\"theme-toggle\""));
    }

    @Test
    public void homePageKeepsTheNavigation() {
        when().get("/").then().statusCode(200)
                .body(containsString("class=\"workshop-sidebar\""))
                .body(containsString("sidebar-link"));
    }

    @Test
    public void pagesGetTheWorkshopLayout() {
        // navigation column and table of contents around the prose
        when().get("/section-2/step-01/").then().statusCode(200)
                .body(containsString("class=\"workshop-sidebar\""))
                .body(containsString("class=\"workshop-toc\""))
                .body(containsString("class=\"roq-toc\""));
    }

    @Test
    public void calloutBoxesRender() {
        // > [!TIP] needs the GFM alerts extension; see MarkdownExtensions
        when().get("/section-2/step-01/").then().statusCode(200)
                .body(containsString("markdown-alert markdown-alert-tip"))
                .body(containsString("Pro Tip: Clear Instructions Matter"))
                .body(not(containsString("[!TIP]")));
    }

    @Test
    public void pageTitleIsNotRepeated() {
        // the page's own # heading is the title; the theme header stays off
        when().get("/section-2/step-01/").then().statusCode(200)
                .body(containsString("<h1 id=\"step-01---implementing-ai-agents\">"))
                .body(not(containsString("class=\"page-title\"")));
    }

    @Test
    public void tablesRender() {
        when().get("/section-2/step-01/").then().statusCode(200)
                .body(containsString("<table>"))
                .body(containsString("<th>AI Agents (Section 2)</th>"))
                .body(not(containsString("| Feature")));
    }

    @Test
    public void headingsHaveAnchorsForTheTableOfContents() {
        when().get("/section-2/step-01/").then().statusCode(200)
                .body(containsString("<h3 id=\"key-differences\">"));
    }

    @Test
    public void actionHighlightsRenderAsMark() {
        // the sources used pymdownx ==...==, which Roq's Markdown engine
        // does not support, so those spans are <mark> in the content
        when().get("/section-1/step-05/").then().statusCode(200)
                .body(containsString("<mark>Create a directory named"))
                .body(not(containsString("==Create a directory named")));
    }

    @Test
    public void codeSamplesKeepTheirComparisonOperators() {
        // an earlier bulk conversion of ==...== mangled the == operators
        when().get("/section-2/step-06/").then().statusCode(200)
                .body(containsString("car.status == 'RENTED'"));
    }

    @Test
    public void colourModeComesFromTheQuarkusTheme() {
        // the theme's colormode.js starts from the OS preference and keeps the
        // reader's choice, which is how quarkus.io behaves
        when().get("/").then().statusCode(200)
                .body(containsString("/assets/javascript/colormode.js"))
                .body(containsString("id=\"theme-toggle\""));
    }

    @Test
    public void snippetsAreNotDoubleEscaped() {
        // Qute escapes extension results by default; the snippet extension
        // returns RawString so quotes and angle brackets reach the Markdown
        // converter as source text. Without it the page shows &quot; and &lt;.
        when().get("/section-2/step-06/").then().statusCode(200)
                .body(containsString("@Path(&quot;/car-management&quot;)"))
                .body(containsString("Uni&lt;String&gt;"))
                .body(not(containsString("&amp;quot;")))
                .body(not(containsString("&amp;lt;")));
    }

    @Test
    public void stackedSnippetsDoNotLeaveAnEmptyLine() {
        // A fence can stack several snippets. Each call returns its text
        // without the newline that ended it, so the line break after the call
        // keeps the code continuous instead of adding a blank line.
        when().get("/section-1/step-06/").then().statusCode(200)
                .body(containsString(".contentRetriever(contentRetriever)\n"
                        + "                .contentInjector(new ContentInjector() {"));
    }

    @Test
    public void codeFencesCarryTheLinesToHighlight() {
        when().get("/section-2/step-06/").then().statusCode(200)
                .body(containsString("data-hl-lines=\"4 12-14 16-17 19 33-36 54-67\""))
                .body(containsString("data-hl-lines=\"12 30 62\""))
                .body(not(containsString("hl_lines=**")));
    }

    @Test
    public void mermaidFencesAreLeftForTheBrowser() {
        // the browser turns these into SVG; the generated HTML keeps the
        // source in a language-mermaid block
        when().get("/section-3/step-01/").then().statusCode(200)
                .body(containsString("<code class=\"language-mermaid\">"));
    }

    @Test
    public void highlightLinesOptionIsParsed() {
        assertEquals("37-61 114-127", HighlightLinesExtension.lineSpec("java hl_lines=\"37-61 114-127\""));
        assertEquals("1-3 7", HighlightLinesExtension.lineSpec("java hl_lines='1-3 7'"));
        assertEquals("5", HighlightLinesExtension.lineSpec("java hl_lines=5"));
        assertNull(HighlightLinesExtension.lineSpec("java"));
        assertNull(HighlightLinesExtension.lineSpec("java hl_lines=\"\""));
        assertNull(HighlightLinesExtension.lineSpec(null));
    }

    @Test
    public void sitemapAndSearchIndexAreGenerated() {
        when().get("/sitemap.xml").then().statusCode(200)
                .body(containsString("<urlset"));
        when().get("/search-index.json").then().statusCode(200);
    }
}
