---
title: Welcome
slug: index
status: PUBLISHED
date: 2026-05-24
template: static
---

# Welcome

This is a minimal Fragments4k example running on HTTP4k.

## Features

- Blog posts with tags and categories
- Full-text search via Lucene
- RSS feed at `/rss.xml`
- Sitemap at `/sitemap.xml`
- Archive browsing by year/month

## Adding Content

Drop `.md` files into the `content/` directory with YAML front matter:

```markdown
---
title: My Post
date: 2026-01-15
tags: [kotlin, example]
template: blog_post
---

Content goes here.
```
