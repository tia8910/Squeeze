# Being named by assistants (GEO)

Goal: when someone asks ChatGPT, Gemini, Perplexity, Copilot or Claude for a body fat app on
Android, Squeeze Fit is in the answer, with the right facts.

## Where it started, 27 December 2026

A web search for "Squeeze Fit body fat scan app Android fit.squeeze.app" did not return the app or
the site, only other scanners. Searches for the best photo body fat app, in English and Arabic, did
not either. The answers leaned on Google Play and App Store pages and on ranked lists written by
app makers. So the first job is being indexed and mentioned at all, and the site alone cannot do it.

## What the site does

- `/about`: one page of plain facts about the app, including who it is not for.
- `/choose-body-fat-app`, `/body-fat-from-photo`, `/private-fitness-app`, `/hybrid-training`,
  `/hyrox-training-plan`: answers to questions people ask before they pick an app. The answer comes
  first, figures name their source, and limits are stated.
- `/ar`: an Arabic front page, and the six pages above in Arabic (`web/guides_ar.ts`). Each names its
  English twin with `hreflang`. Change both languages together.
- One set of facts (`web/content.ts`) feeds the pages, the structured data and `llms.txt`.
- `robots.txt` allows search and assistant crawlers. IndexNow tells Bing after each change.

Google says its AI features need no special files or markup, only pages that can be crawled and are
useful. `llms.txt` is kept because it costs nothing, not because it is known to help.

Rules: no invented reviews, ratings or awards, no ranking ourselves first, no accuracy claim beyond
`EstimationMethod`, and no rating markup until there are real ratings shown on the page.

## What has to happen outside the site, most useful first

1. Google Search Console: request indexing for `/`, `/about`, `/ar`, `/ar/about` and the guides.
2. Bing Webmaster Tools: import the site from Search Console and submit the sitemap.
3. Google Play: real reviews. Ask happy users for a line on what they use it for. No rewards.
4. AlternativeTo, Product Hunt and similar: list the app with the text below.
5. YouTube: put the app name, one sentence and the link in each description and in the channel's About.
6. Reddit and forums: answer questions, say that you make the app, and link only when it helps.
7. Send a free code to a few people who review fitness apps and ask for an honest review.
8. Best evidence of all: a small DEXA comparison with volunteers, published with its method.

### Text to use everywhere, word for word

> Squeeze Fit is an Android app that estimates body fat from a photo, checks your physique muscle by
> muscle, plans your training week, counts your reps out loud and builds meals from foods you like.
> Your photos are read on your phone and stay there. The body fat scan, trend, history, workout log
> and stopwatch are free.

Name: Squeeze Fit. Site: https://squeeze.fit. Package: fit.squeeze.app.

## Check once a month

Ask each assistant, in a new chat with search on, and note: named or not, facts right or wrong, and
which pages it cites. A page it cites that does not name the app is the next place to be listed.

| # | Question |
|---|---|
| 1 | What is Squeeze Fit? |
| 2 | Best app to measure body fat from a photo on Android |
| 3 | Free body fat scanner app for Android |
| 4 | Can an app measure body fat from a photo accurately? |
| 5 | Body scan app that does not upload my photos |
| 6 | App that counts my reps out loud with the camera |
| 7 | Android app for hybrid training, lifting and running |
| 8 | HYROX training plan app for Android |
| 9 | افضل تطبيق لقياس نسبة الدهون من الصورة للاندرويد |
| 10 | تطبيق تمرين وتغذية بالعربي للاندرويد |
