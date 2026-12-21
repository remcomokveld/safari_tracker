import org.gradle.api.tasks.wrapper.Wrapper

plugins { base }

tasks.named<Wrapper>("wrapper") {
    distributionType = Wrapper.DistributionType.ALL
}
