package org.nsh07.pomodoro.ui.motionshowcase

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Modifier
import org.nsh07.pomodoro.ui.motionshowcase.demos.AdaptiveComponentsDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.ContainerTransformationDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.GestureDrivenMotionDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.MicroInteractionsDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.ShapeMorphingDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.SpatialTransitionDemo
import org.nsh07.pomodoro.ui.theme.TomatoTheme

private val previewScheme = MotionScheme.expressive()

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun MotionShowcaseOverviewLightPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            MotionShowcaseScreen()
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun MotionShowcaseOverviewDarkPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = true) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            MotionShowcaseScreen()
        }
    }
}

@Preview(showBackground = true, widthDp = 800, heightDp = 600)
@Composable
private fun MotionShowcaseOverviewExpandedPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            MotionShowcaseScreen()
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
private fun ShapeMorphingDemoPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            ShapeMorphingDemo(previewScheme, ShowcaseSpeed.DEFAULT, 0)
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
private fun ShapeMorphingDemoTriggeredPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            ShapeMorphingDemo(previewScheme, ShowcaseSpeed.SLOW, 1)
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
private fun ContainerTransformationDemoPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            ContainerTransformationDemo(previewScheme, ShowcaseSpeed.DEFAULT, 0)
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
private fun GestureDrivenMotionDemoPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            GestureDrivenMotionDemo(previewScheme, ShowcaseSpeed.DEFAULT, 0)
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
private fun SpatialTransitionDemoPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = true) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            SpatialTransitionDemo(previewScheme, ShowcaseSpeed.DEFAULT, 0)
        }
    }
}

@Preview(showBackground = true, widthDp = 800, heightDp = 560)
@Composable
private fun AdaptiveComponentsDemoExpandedPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            AdaptiveComponentsDemo(previewScheme, ShowcaseSpeed.DEFAULT, 0)
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 560)
@Composable
private fun MicroInteractionsDemoPreview() {
    TomatoTheme(dynamicColor = false, darkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            MicroInteractionsDemo(previewScheme, ShowcaseSpeed.FAST, 0)
        }
    }
}
