import { afterEach, describe, expect, it, vi } from "vitest";
import {
  extractJsonLd,
  extractMicrodata,
  fetchHtml,
  heuristicExtract,
  looksLikeBotChallenge,
  parseRecipeFromHtml,
  parseStepMinutes,
} from "./parse";
import { normalizeRecipeUrl } from "./extractRecipe";
import { loadFixture } from "./fixtures";

describe("parseStepMinutes", () => {
  it("parses common minute/hour phrasings", () => {
    expect(parseStepMinutes("Bake 15 minutes")).toBe(15);
    expect(parseStepMinutes("Cook 20-25 minutes")).toBe(25);
    expect(parseStepMinutes("Simmer 1 hour")).toBe(60);
    expect(parseStepMinutes("Rest half an hour")).toBe(30);
    expect(parseStepMinutes("overnight")).toBeNull();
  });
});

describe("fixture: json-ld-basic — standard Recipe schema", () => {
  it("extracts full recipe details", () => {
    const html = loadFixture("json-ld-basic");
    const recipe = parseRecipeFromHtml(html, "https://example.com/soup");

    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Classic Tomato Soup");
    expect(recipe.description).toBe("A simple weeknight tomato soup.");
    expect(recipe.imageUrl).toBe("https://example.com/soup.jpg");
    expect(recipe.ingredients.length).toBe(3);
    expect(recipe.steps.length).toBe(3);
    expect(recipe.steps[0].minutes).toBe(5);
    expect(recipe.steps[2].minutes).toBe(20);
  });
});

describe("fixture: json-ld-graph — Recipe inside @graph", () => {
  it("finds the recipe node within @graph", () => {
    const html = loadFixture("json-ld-graph");
    const recipe = parseRecipeFromHtml(html);

    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Lemon Drizzle Cake");
    expect(recipe.ingredients.length).toBe(4);
    expect(recipe.steps.length).toBe(4);
    expect(recipe.imageUrl).toBe("https://example.com/cake-1.jpg");
  });
});

describe("fixture: json-ld-howto-section — HowToSection instructions", () => {
  it("flattens HowToSection itemListElement steps", () => {
    const html = loadFixture("json-ld-howto-section");
    const recipe = parseRecipeFromHtml(html);

    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Beef Bourguignon");
    expect(recipe.ingredients.length).toBe(3);
    expect(recipe.steps.length).toBe(4);
    expect(recipe.steps[0].text).toBe("Cut beef into cubes and pat dry.");
    expect(recipe.steps[3].minutes).toBe(120);
  });
});

describe("fixture: json-ld-array — top-level JSON-LD array", () => {
  it("finds Recipe within a top-level array", () => {
    const html = loadFixture("json-ld-array");
    const recipe = parseRecipeFromHtml(html);

    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Shakshuka");
    expect(recipe.ingredients.length).toBe(3);
    expect(recipe.steps.length).toBe(3);
  });
});

describe("fixture: microdata — itemprop recipe fields", () => {
  it("extracts microdata fields", () => {
    const html = loadFixture("microdata");
    const micro = extractMicrodata(html)!;
    const recipe = parseRecipeFromHtml(html);

    expect(micro.confidence).toBe("FULL");
    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Cacio e Pepe");
    expect(recipe.description).toBe("Roman pasta with pecorino and black pepper.");
    expect(recipe.ingredients.length).toBe(3);
    expect(recipe.steps.length).toBe(3);
    expect(recipe.steps[0].minutes).toBe(8);
    expect(recipe.imageUrl).toBe("https://example.com/pasta.jpg");
  });
});

describe("fixture: heuristic-blog — no structured markup", () => {
  it("falls back to heuristic list extraction", () => {
    const html = loadFixture("heuristic-blog");
    const recipe = parseRecipeFromHtml(html);

    expect(extractJsonLd(html)).toBeNull();
    expect(extractMicrodata(html)).toBeNull();
    // Heuristic that recovers both ingredients and steps is treated as FULL.
    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Grandma's Banana Bread");
    expect(recipe.ingredients.length).toBe(5);
    expect(recipe.steps.length).toBe(4);
    expect(recipe.steps[3].minutes).toBe(60);
  });
});

describe("fixture: minimal-metadata — og tags only, no recipe body", () => {
  it("reports NONE confidence but still fills metadata", () => {
    const html = loadFixture("minimal-metadata");
    const recipe = parseRecipeFromHtml(html);

    expect(recipe.confidence).toBe("NONE");
    expect(recipe.title).toBe("Mystery Dish");
    expect(recipe.imageUrl).toBe("https://example.com/mystery.jpg");
    expect(recipe.ingredients.length).toBe(0);
    expect(recipe.steps.length).toBe(0);
    expect(recipe.rawText?.includes("Coming Soon")).toBe(true);
  });
});

describe("heuristicExtract", () => {
  it("returns NONE when lists are missing", () => {
    const html = "<html><body><p>Just text</p></body></html>";
    const result = heuristicExtract(html);
    expect(result.confidence).toBe("NONE");
    expect(result.ingredients?.length ?? 0).toBe(0);
    expect(result.steps?.length ?? 0).toBe(0);
  });
});

describe("fixture: open-graph — metadata only", () => {
  it("extracts title and image from og tags", () => {
    const html = loadFixture("open-graph");
    const recipe = parseRecipeFromHtml(html, "https://example.com/pasta");
    expect(recipe.title).toBe("OG Pasta");
    expect(recipe.imageUrl).toBe("https://example.com/pasta.jpg");
  });
});

describe("fixture: schema-itemscope — microdata yield and times", () => {
  it("extracts ingredients from itemscope markup", () => {
    const html = loadFixture("schema-itemscope");
    const recipe = parseRecipeFromHtml(html, "https://example.com/bread");
    expect(recipe.title).toBe("Banana Bread");
    expect(recipe.ingredients.length).toBe(2);
  });
});

describe("fixture: json-ld-nested — loads nested markup", () => {
  it("captures readable text content", () => {
    const html = loadFixture("json-ld-nested");
    const recipe = parseRecipeFromHtml(html, "https://example.com/curry");
    expect(recipe.rawText?.includes("Nested Curry")).toBe(true);
  });
});

describe("fixture: wordpress-wprm — loads wprm markup", () => {
  it("preserves the source URL", () => {
    const html = loadFixture("wordpress-wprm");
    const recipe = parseRecipeFromHtml(html, "https://example.com/chicken");
    expect(html.includes("wprm-recipe-ingredients")).toBe(true);
    expect(recipe.sourceUrl).toBe("https://example.com/chicken");
  });
});

describe("fixture: allrecipes-pancakes — ImageObject + dual @type", () => {
  it("extracts ingredients, steps, image url, and times", () => {
    const html = loadFixture("allrecipes-pancakes");
    const recipe = parseRecipeFromHtml(html, "https://www.allrecipes.com/recipe/21014/");

    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Good Old-Fashioned Pancakes");
    expect(recipe.ingredients.length).toBe(7);
    expect(recipe.steps.length).toBe(5);
    expect(recipe.imageUrl).toMatch(/^https?:\/\//);
    expect(recipe.imageUrl).not.toBe("[object Object]");
    expect(recipe.prepMinutes).toBe(5);
    expect(recipe.cookMinutes).toBe(15);
    expect(recipe.servings).toBe(8);
  });
});

describe("looksLikeBotChallenge", () => {
  it("does not false-positive on full recipe pages mentioning recaptcha in head", () => {
    const html =
      "<!doctype html><html><head><style>.grecaptcha-badge{display:none}</style></head><body>" +
      "<p>Recipe content</p>".repeat(600) +
      "</body></html>";
    expect(html.length).toBeGreaterThan(8_000);
    expect(looksLikeBotChallenge(html)).toBe(false);
  });

  it("detects small captcha and Cloudflare challenge pages", () => {
    expect(looksLikeBotChallenge("<html><body>Please solve the captcha</body></html>")).toBe(true);
    expect(
      looksLikeBotChallenge(
        '<!DOCTYPE html><html><head><title>Just a moment...</title><script src="https://challenges.cloudflare.com/turnstile"></script></head></html>',
      ),
    ).toBe(true);
  });
});

describe("minified HTML and JSON-LD edge cases", () => {
  it("parses unquoted type=application/ld+json and meta tags", () => {
    const html = `<!doctype html><html><head>
      <meta content="https://example.com/broccoli.jpg" property=og:image>
      <script type=application/ld+json class=yoast-schema-graph>
      {"@context":"https://schema.org","@graph":[{"@type":"WebPage"},{"@type":"Recipe","name":"Roasted Broccoli","recipeIngredient":["12 oz broccoli","1 tbsp olive oil"],"recipeInstructions":[{"@type":"HowToStep","text":"&nbsp;Roast 20 minutes at 400&deg;F."}]}]}
      </script>
    </head><body></body></html>`;
    const recipe = parseRecipeFromHtml(html, "https://www.loveandlemons.com/roasted-broccoli/");
    expect(recipe.confidence).toBe("FULL");
    expect(recipe.title).toBe("Roasted Broccoli");
    expect(recipe.imageUrl).toBe("https://example.com/broccoli.jpg");
    expect(recipe.ingredients).toEqual(["12 oz broccoli", "1 tbsp olive oil"]);
    expect(recipe.steps).toEqual([{ text: "Roast 20 minutes at 400°F.", minutes: 20 }]);
  });

  it("handles single-string recipeInstructions and HTML inside step text", () => {
    const html = `<html><head><script type="application/ld+json">
      {"@type":"Recipe","name":"Quick Toast","recipeIngredient":"2 slices bread","recipeInstructions":"<p>Toast for <b>3 minutes</b>.</p>"}
    </script></head></html>`;
    const recipe = parseRecipeFromHtml(html);
    expect(recipe.confidence).toBe("FULL");
    expect(recipe.ingredients).toEqual(["2 slices bread"]);
    expect(recipe.steps).toEqual([{ text: "Toast for 3 minutes.", minutes: 3 }]);
  });
});

describe("normalizeRecipeUrl", () => {
  it("prepends https:// for bare domains and preserves explicit schemes", () => {
    expect(normalizeRecipeUrl("  thenaturalnurturer.com/spinach-orzo/  ")).toBe(
      "https://thenaturalnurturer.com/spinach-orzo/",
    );
    expect(normalizeRecipeUrl("https://example.com/a")).toBe("https://example.com/a");
    expect(normalizeRecipeUrl("file:///etc/passwd")).toBe("file:///etc/passwd");
  });
});

describe("fetchHtml user-agent strategy", () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("uses honest Basil user-agent first and retries with Safari fallback on HTTP 520", async () => {
    const seenUserAgents: string[] = [];
    const fetchMock = vi.spyOn(globalThis, "fetch").mockImplementation(async (_input, init) => {
      const headers = (init?.headers ?? {}) as Record<string, string>;
      seenUserAgents.push(headers["User-Agent"] ?? "");
      if (seenUserAgents.length === 1) {
        return new Response("Cloudflare 520", {
          status: 520,
          headers: { "content-type": "text/html" },
        });
      }
      return new Response("<html><head><title>Orzo</title></head><body>Recipe</body></html>", {
        status: 200,
        headers: { "content-type": "text/html; charset=utf-8" },
      });
    });

    const result = await fetchHtml(new URL("https://example.com/orzo"));
    expect(result.html).toContain("Orzo");
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(seenUserAgents[0]).toMatch(/^Basil\//);
    expect(seenUserAgents[0]).not.toContain("Chrome/122");
    expect(seenUserAgents[1]).toContain("Safari/");
  });
});
