package kr.toxicity.hud.command

class TabStack(
    private val names: Collection<String>
) : Iterable<String> {
    override fun iterator(): Iterator<String> = names.iterator()
}
