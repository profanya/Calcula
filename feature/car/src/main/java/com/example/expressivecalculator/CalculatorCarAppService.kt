package com.example.expressivecalculator

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.CarText
import androidx.car.app.model.Header
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator

class CalculatorCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = CalculatorCarSession()
}

private class CalculatorCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = CalculatorCarScreen(carContext)
}

private class CalculatorCarScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val row = Row.Builder()
            .setTitle("Калькула")
            .addText("Откройте приложение на телефоне: расчёты, история и память доступны там.")
            .build()
        val pane = Pane.Builder()
            .addRow(row)
            .build()
        val header = Header.Builder()
            .setTitle(CarText.create("Калькула"))
            .setStartHeaderAction(Action.APP_ICON)
            .build()
        return PaneTemplate.Builder(pane)
            .setHeader(header)
            .build()
    }
}