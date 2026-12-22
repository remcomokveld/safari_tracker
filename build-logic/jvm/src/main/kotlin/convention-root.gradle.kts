import org.gradle.api.tasks.wrapper.Wrapper

plugins {
    base
    id("convention-formatting")
}

tasks.named<Wrapper>("wrapper") {
    distributionType = Wrapper.DistributionType.ALL
}

registerModuleConventionCheck()
