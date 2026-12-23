// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 MAIGUS

package com.maigus.aynehacalculator

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat

/**
 * Page « Apprendre » (version 1.4.0) :
 *  1. « Regarde bien » : un grand chiffre AYNEHA, sa valeur en points, et « Redessiner ».
 *  2. Les 10 chiffres AYNEHA, mélangés à chaque ouverture de la page ; un appui en montre un en grand.
 *  3. Le quiz « Quel chiffre est-ce ? » : 10 questions, 3 choix chacune, score en étoiles.
 *  4. « Écris un nombre en AYNEHA » : le nombre tapé s'affiche en chiffres AYNEHA.
 * Aucune donnée n'est enregistrée ni envoyée.
 */
class ApprendrePage(private val activity: Activity, private val root: View) {

    private val glyphs = Array(10) { String(Character.toChars(0x10FF7C + it)) }
    private val font = ResourcesCompat.getFont(activity, R.font.ayneha_pro)
    private fun color(id: Int) = ContextCompat.getColor(activity, id)
    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), activity.resources.displayMetrics).toInt()

    private val bigDigit: TextView = root.findViewById(R.id.learn_big_digit)
    private val dots: LinearLayout = root.findViewById(R.id.learn_dots)
    private val grid: GridLayout = root.findViewById(R.id.learn_grid)
    private val quizDigit: TextView = root.findViewById(R.id.quiz_digit)
    private val quizScore: TextView = root.findViewById(R.id.quiz_score)
    private val quizQuestion: TextView = root.findViewById(R.id.quiz_question)
    private val quizReplay: TextView = root.findViewById(R.id.quiz_replay)
    private val choices: List<TextView> = listOf(
        root.findViewById(R.id.quiz_choice_1),
        root.findViewById(R.id.quiz_choice_2),
        root.findViewById(R.id.quiz_choice_3)
    )
    private val writeInput: EditText = root.findViewById(R.id.write_input)
    private val writeResult: TextView = root.findViewById(R.id.write_result)
    private val writeScroll: HorizontalScrollView = root.findViewById(R.id.write_scroll)

    private var selected = 5
    private val gridCells = mutableMapOf<Int, TextView>()

    // Quiz
    private var questions: List<Int> = emptyList()
    private var qIndex = 0
    private var good = 0
    private var waiting = false

    init {
        root.findViewById<TextView>(R.id.learn_redraw).setOnClickListener { animateDigit() }
        quizReplay.setOnClickListener { startQuiz() }
        choices.forEach { c -> c.setOnClickListener { answer(c) } }
        writeInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { showWritten(s?.toString().orEmpty()) }
        })
        shuffleGrid()
        select(selected, animate = false)
        startQuiz()
    }

    /** Appelée à chaque ouverture de la page : les chiffres sont mélangés à nouveau. */
    fun onShow() {
        shuffleGrid()
        select(selected, animate = true)
    }

    // ---------- 1 et 2 : regarder un chiffre ----------

    private fun shuffleGrid() {
        grid.removeAllViews()
        gridCells.clear()
        val order = (0..9).shuffled()
        order.forEachIndexed { i, n ->
            val cell = TextView(activity).apply {
                text = glyphs[n]
                typeface = font
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setOnClickListener { select(n, animate = true) }
            }
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(i / 5, 1f), GridLayout.spec(i % 5, 1f)
            ).apply {
                width = 0
                height = dp(56)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(cell, lp)
            gridCells[n] = cell
        }
        paintGrid()
    }

    private fun paintGrid() {
        gridCells.forEach { (n, cell) ->
            val on = n == selected
            cell.setBackgroundResource(if (on) R.drawable.grille_on else R.drawable.grille_bg)
            cell.setTextColor(color(if (on) R.color.white else R.color.ayneha_sable))
        }
    }

    private fun select(n: Int, animate: Boolean) {
        selected = n
        bigDigit.text = glyphs[n]
        dots.removeAllViews()
        repeat(n) {
            dots.addView(View(activity).apply { setBackgroundResource(R.drawable.point_bg) },
                LinearLayout.LayoutParams(dp(12), dp(12)).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        paintGrid()
        if (animate) animateDigit()
    }

    /** « Redessiner » : le chiffre réapparaît en grandissant, pour bien le regarder. */
    private fun animateDigit() {
        bigDigit.alpha = 0f
        bigDigit.scaleX = 0.4f
        bigDigit.scaleY = 0.4f
        bigDigit.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(650).start()
    }

    // ---------- 3 : le quiz ----------

    private fun startQuiz() {
        questions = (0..9).shuffled()
        qIndex = 0
        good = 0
        waiting = false
        quizReplay.visibility = View.GONE
        quizQuestion.setText(R.string.quiz_question)
        choices.forEach { it.visibility = View.VISIBLE }
        quizDigit.visibility = View.VISIBLE
        showQuestion()
    }

    private fun showQuestion() {
        val n = questions[qIndex]
        quizDigit.text = glyphs[n]
        val opts = ((0..9).filter { it != n }.shuffled().take(2) + n).shuffled()
        choices.forEachIndexed { i, c ->
            c.text = opts[i].toString()
            c.tag = opts[i]
            c.setTextColor(color(R.color.ayneha_sable))
            c.setBackgroundResource(R.drawable.choix_bg)
        }
        quizScore.text = activity.getString(R.string.quiz_score_format, qIndex + 1, good)
    }

    private fun answer(c: TextView) {
        if (waiting) return
        waiting = true
        val n = questions[qIndex]
        val ok = c.tag == n
        if (ok) good++
        // La bonne réponse s'allume en vert ; une mauvaise réponse choisie s'allume en rouge.
        choices.forEach { ch ->
            when {
                ch.tag == n -> ch.setTextColor(color(R.color.ayneha_vert))
                ch === c -> ch.setTextColor(color(R.color.ayneha_rouge))
            }
        }
        quizScore.text = activity.getString(R.string.quiz_score_format, qIndex + 1, good)
        root.postDelayed({
            waiting = false
            qIndex++
            if (qIndex < 10) showQuestion() else endQuiz()
        }, 900)
    }

    private fun endQuiz() {
        quizQuestion.text = activity.getString(R.string.quiz_end_format, good)
        quizScore.text = "★ $good"
        choices.forEach { it.visibility = View.GONE }
        quizDigit.visibility = View.GONE
        quizReplay.visibility = View.VISIBLE
    }

    // ---------- 4 : écrire un nombre ----------

    private fun showWritten(s: String) {
        val digits = s.filter { it in '0'..'9' }
        val sb = StringBuilder()
        for (ch in digits) sb.append(glyphs[ch - '0'])
        // Les caractères AYNEHA sont traités de gauche à droite par Android :
        // on inverse la chaîne pour que le premier chiffre soit à droite (comme sur la calculatrice).
        writeResult.text = StringBuilder(sb.toString()).reverse().toString()
        writeScroll.post { writeScroll.scrollTo(0, 0) }
    }
}
