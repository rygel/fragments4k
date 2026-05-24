---
title: Hello World
date: 2026-05-24
tags: [kotlin, example]
categories: [tutorial]
visible: true
template: blog_post
---

# Hello World

This is your first blog post powered by Fragments4k.

## How It Works

The `MinimalExample.kt` file wires up:

1. `FileSystemFragmentRepository` to read `.md` files from disk
2. `BlogEngine` and `StaticPageEngine` to manage content
3. `LuceneSearchEngine` for full-text search
4. `FragmentsEngine` as the facade tying everything together
5. `FragmentsHttp4kAdapter` to expose all routes via HTTP4k

## Customizing

Edit the Pebble templates in `src/main/resources/templates/` to change the look and feel.
