#include "BluetoothSerial.h"
BluetoothSerial SerialBT;

/* =====================
   MOTOR PINS
===================== */
#define ENA 25
#define IN1 26
#define IN2 27

#define ENB 32
#define IN3 14
#define IN4 12

#define PWM_CH_A 0
#define PWM_CH_B 1

/* =====================
   TUNING ZONE
===================== */
int BASE_SPEED = 120;
int LEFT_BIAS  = 0;
int KICK_PWM   = 170;
int KICK_TIME  = 40;
int MOVE_TIME  = 150;

void setup() {
  Serial.begin(115200);
  SerialBT.begin("MARK-03");

  pinMode(IN1, OUTPUT);
  pinMode(IN2, OUTPUT);
  pinMode(IN3, OUTPUT);
  pinMode(IN4, OUTPUT);

  ledcSetup(PWM_CH_A, 1000, 8);
  ledcSetup(PWM_CH_B, 1000, 8);
  ledcAttachPin(ENA, PWM_CH_A);
  ledcAttachPin(ENB, PWM_CH_B);

  stopMotors();
}

void loop() {

  if (SerialBT.available()) {
    String cmd = SerialBT.readStringUntil('\n');
    cmd.trim();

    /* === ORIGINAL BODY TRACKING === */
    if (cmd == "L1") turnLeft();
    else if (cmd == "R1") turnRight();

  }

}

/* =====================
   ORIGINAL MOVEMENT
===================== */

void turnLeft() {

  ledcWrite(PWM_CH_A, KICK_PWM + LEFT_BIAS);
  ledcWrite(PWM_CH_B, KICK_PWM);
  delay(KICK_TIME);

  digitalWrite(IN1, LOW);
  digitalWrite(IN2, HIGH);
  digitalWrite(IN3, LOW);
  digitalWrite(IN4, HIGH);

  ledcWrite(PWM_CH_A, BASE_SPEED + LEFT_BIAS);
  ledcWrite(PWM_CH_B, BASE_SPEED);

  delay(MOVE_TIME);
  stopMotors();
}

void turnRight() {

  ledcWrite(PWM_CH_A, KICK_PWM + LEFT_BIAS);
  ledcWrite(PWM_CH_B, KICK_PWM);
  delay(KICK_TIME);

  digitalWrite(IN1, HIGH);
  digitalWrite(IN2, LOW);
  digitalWrite(IN3, HIGH);
  digitalWrite(IN4, LOW);

  ledcWrite(PWM_CH_A, BASE_SPEED + LEFT_BIAS);
  ledcWrite(PWM_CH_B, BASE_SPEED);

  delay(MOVE_TIME);
  stopMotors();
}

/* =====================
   STOP
===================== */

void stopMotors() {

  digitalWrite(IN1, LOW);
  digitalWrite(IN2, LOW);
  digitalWrite(IN3, LOW);
  digitalWrite(IN4, LOW);

  ledcWrite(PWM_CH_A, 0);
  ledcWrite(PWM_CH_B, 0);
}
