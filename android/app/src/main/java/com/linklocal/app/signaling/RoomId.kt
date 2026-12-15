package com.linklocal.app.signaling

/** Short room codes such as "K7P2QX". Look-alike characters (0/O, 1/I/L) are left out. */
object RoomId {
  private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

  fun generate(length: Int = 6): String = (1..length).map { ALPHABET.random() }.joinToString("")
}
