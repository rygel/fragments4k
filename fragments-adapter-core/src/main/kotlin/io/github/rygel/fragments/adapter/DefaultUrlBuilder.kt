package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentTemplates

fun defaultUrlBuilder(fragment: Fragment): String =
    when (fragment.template) {
        FragmentTemplates.BLOG, FragmentTemplates.BLOG_POST -> {
            val date = fragment.date ?: return "/${fragment.slug}"
            "/blog/${date.year}/${"%02d".format(date.monthValue)}/${fragment.slug}"
        }

        else -> {
            "/page/${fragment.slug}"
        }
    }
