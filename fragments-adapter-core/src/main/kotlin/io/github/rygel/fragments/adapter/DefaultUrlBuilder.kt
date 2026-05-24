package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentTemplates
import java.util.Locale

fun defaultUrlBuilder(fragment: Fragment): String =
    when (fragment.template) {
        FragmentTemplates.BLOG, FragmentTemplates.BLOG_POST -> {
            val date = fragment.date ?: return "/${fragment.slug}"
            "/blog/${date.year}/${String.format(Locale.US, "%02d", date.monthValue)}/${fragment.slug}"
        }

        else -> {
            "/page/${fragment.slug}"
        }
    }
