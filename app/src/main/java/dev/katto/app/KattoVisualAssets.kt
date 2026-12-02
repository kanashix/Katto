package dev.katto.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import java.util.Locale

// See docs/design/subscription-catalog.md for brand artwork and the bundled notices.
data class SubscriptionService(val id:String,val name:String,val category:String,val aliases:List<String>,val color:String,val plate:String,val paths:List<String>,val artwork:Int?=null) {
    val hasIcon: Boolean get() = artwork != null || paths.isNotEmpty()
}
val subscriptionCatalog = listOf(
    SubscriptionService("netflix", "Netflix", "Vídeo", listOf("NETFLIX"), "#E50914", "#0A0A11", listOf("m5.398 0 8.348 23.602c2.346.059 4.856.398 4.856.398L10.113 0H5.398zm8.489 0v9.172l4.715 13.33V0h-4.715zM5.398 1.5V24c1.873-.225 2.81-.312 4.715-.398V14.83L5.398 1.5z")),
    SubscriptionService("disneyplus", "Disney+", "Vídeo", listOf("DISNEY PLUS", "DISNEYPLUS", "DISNEY+"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_disneyplus),
    SubscriptionService("primevideo", "Prime Video", "Vídeo", listOf("PRIME VIDEO", "PRIMEVIDEO"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_primevideo),
    SubscriptionService("max", "HBO Max", "Vídeo", listOf("HBO MAX", "HBOMAX"), "#000000", "#E2E7EA", listOf("M7.042 16.896H4.414v-3.754H2.708v3.754H.01L0 7.22h2.708v3.6h1.706v-3.6h2.628zm12.043.046C21.795 16.94 24 14.689 24 11.978a4.89 4.89 0 0 0-4.915-4.92c-2.707-.002-4.09 1.991-4.432 2.795.003-1.207-1.187-2.632-2.58-2.634H7.59v9.674l4.181.001c1.686 0 2.886-1.46 2.888-2.713.385.788 1.72 2.762 4.427 2.76zm-7.665-3.936c.387 0 .692.382.692.817 0 .435-.305.817-.692.817h-1.33v-1.634zm.005-3.633c.387 0 .692.382.692.817 0 .436-.305.818-.692.818h-1.33V9.373zm1.77 2.607c.305-.039.813-.387.992-.61-.063.276-.068 1.074.006 1.35-.204-.314-.688-.701-.998-.74zm3.43 0a2.462 2.462 0 1 1 4.924 0 2.462 2.462 0 0 1-4.925 0zm2.462 1.936a1.936 1.936 0 1 0 0-3.872 1.936 1.936 0 0 0 0 3.872Z")),
    SubscriptionService("globoplay", "Globoplay", "Vídeo", listOf("GLOBOPLAY"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_globoplay),
    SubscriptionService("paramountplus", "Paramount+", "Vídeo", listOf("PARAMOUNT PLUS", "PARAMOUNTPLUS", "PARAMOUNT+"), "#0064FF", "#0A0A11", listOf("M16.347 21.373c.057-.084.151-.314-.025-.74l-.53-1.428c-.073-.182.084-.293.19-.173 0 0 1.004 1.157 1.264 1.64l.495.822c.425.028 1.6.06 2.732.06a3.26 3.26 0 0 1-.316-.364c-1.93-2.392-3.154-3.724-3.166-3.737-.391-.426-.572-.508-.87-.643a4.82 4.82 0 0 1-.138-.065v.364c0 .047-.057.073-.086.022l-2.846-5.001a1.598 1.598 0 0 0-.508-.587l-.277-.194-1.354 3.123c.212 0 .354.216.27.409l-1.25 2.893h1.147c.443 0 .883.087 1.294.255l.302.125s-.913 1.878-.913 2.867c0 .181.028.362.075.534h2.104l-.096-.595s1.266.294 2.502.413M12 2.437c-6.627 0-12 5.373-12 12 0 2.669.873 5.133 2.346 7.126.503-.218.783-.542.983-.791l2.234-2.858a.467.467 0 0 1 .179-.138l.336-.146 3.674-4.659.534-.417 1.094-1.524a.482.482 0 0 1 .101-.102l.478-.347a.34.34 0 0 1 .398-.004l.578.407c.308.216.557.504.726.84l2.322 4.077c.051.09.09.129.182.174.454.227.732.268 1.33.913.277.304 1.495 1.666 3.203 3.784.236.318.538.588.963.783A11.948 11.948 0 0 0 24 14.437c0-6.627-5.373-12-12-12M3.236 15.1l-.778-.253-.48.662v-.818l-.778-.253.778-.253v-.818l.48.662.778-.253-.48.662Zm-.185 2.676-.252.778-.253-.778h-.818l.661-.481-.253-.777.663.48.66-.48-.252.777.662.481Zm.156-6.195.253.778-.661-.48-.663.48.253-.778-.66-.48h.817l.253-.778.252.777h.818Zm1.314-1.76L4.04 9.16l-.778.253.48-.661-.48-.663.778.254.48-.662v.818l.778.253-.777.252Zm2.045-2.862-.253.777-.252-.777h-.818l.662-.48-.253-.778.661.48.661-.48-.252.777.662.48Zm2.577-1.313-.48.661V5.49l-.779-.254.778-.253v-.817l.48.66.78-.253-.481.663.48.66zm3.265-.75.253.778-.661-.48-.662.48.252-.777-.66-.481h.818L12 3.637l.252.778h.818zm2.93.595v.816l-.481-.661-.777.252.48-.662-.48-.662.777.253.48-.66v.817l.779.252zm5.426 8.285.778.253.48-.662v.818l.778.253-.778.253v.818l-.48-.662-.778.253.48-.662zm-3.077-6.04-.253-.777h-.818l.662-.48-.253-.778.662.48.662-.48-.254.778.662.48h-.818zm1.792 2.086v-.818l-.777-.252.777-.253V7.68l.481.662.777-.254-.48.663.48.66-.777-.252zm1.469 1.278.253-.777.254.777h.816l-.66.481.252.778-.662-.48-.661.48.253-.778-.662-.48zm.506 6.676-.253.778-.253-.778h-.817l.662-.481-.253-.777.66.48.663-.48-.253.777.661.481zm-12.08-.615.76-1.588c.024-.048-.032-.108-.067-.067l-.664.668c-.313.329-.847 1.25-.95 1.421l-.808 1.335a.109.109 0 0 1 .1.162l-.739 1.238c-.18.309.145.523.189.452 1.157-1.868 1.832-1.719 1.832-1.719l.387-.897c.022-.047-.001-.1-.05-.12-.12-.05-.316-.27.01-.885z")),
    SubscriptionService("crunchyroll", "Crunchyroll", "Vídeo", listOf("CRUNCHYROLL"), "#FF5E00", "#0A0A11", listOf("M2.909 13.436C2.914 7.61 7.642 2.893 13.468 2.898c5.576.005 10.137 4.339 10.51 9.819q.021-.351.022-.706C24.007 5.385 18.64.006 12.012 0S.007 5.36 0 11.988 5.36 23.994 11.988 24q.412 0 .815-.027c-5.526-.338-9.9-4.928-9.894-10.538Zm16.284.155a4.1 4.1 0 0 1-4.095-4.103 4.1 4.1 0 0 1 2.712-3.855 8.95 8.95 0 0 0-4.187-1.037 9.007 9.007 0 1 0 8.997 9.016q-.001-.847-.15-1.651a4.1 4.1 0 0 1-3.278 1.63Z")),
    SubscriptionService("appletv", "Apple TV+", "Vídeo", listOf("APPLE TV PLUS", "APPLE TV+"), "#000000", "#E2E7EA", listOf("M20.57 17.735h-1.815l-3.34-9.203h1.633l2.02 5.987c.075.231.273.9.586 2.012l.297-.997.33-1.006 2.094-6.004H24zm-5.344-.066a5.76 5.76 0 0 1-1.55.207c-1.23 0-1.84-.693-1.84-2.087V9.646h-1.063V8.532h1.121V7.081l1.476-.602v2.062h1.707v1.113H13.38v5.805c0 .446.074.75.214.932.14.182.396.264.75.264.207 0 .495-.041.883-.115zm-7.29-5.343c.017 1.764 1.55 2.358 1.567 2.366-.017.042-.248.842-.808 1.658-.487.71-.99 1.418-1.79 1.435-.783.016-1.03-.462-1.93-.462-.89 0-1.17.445-1.913.478-.758.025-1.344-.775-1.838-1.484-.998-1.451-1.765-4.098-.734-5.88.51-.89 1.426-1.451 2.416-1.46.75-.016 1.468.512 1.93.512.461 0 1.327-.627 2.234-.536.38.016 1.452.157 2.136 1.154-.058.033-1.278.743-1.27 2.219M6.468 7.988c.404-.495.685-1.18.61-1.864-.585.025-1.294.388-1.723.883-.38.437-.71 1.138-.619 1.806.652.05 1.328-.338 1.732-.825Z")),
    SubscriptionService("youtube", "YouTube Premium", "Vídeo", listOf("YOUTUBE PREMIUM", "YOUTUBE MUSIC PREMIUM"), "#FF0000", "#0A0A11", listOf("M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z")),
    SubscriptionService("spotify", "Spotify", "Música", listOf("SPOTIFY"), "#1ED760", "#0A0A11", listOf("M12 0C5.4 0 0 5.4 0 12s5.4 12 12 12 12-5.4 12-12S18.66 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-2.82-1.74-6.36-2.101-10.561-1.141-.418.122-.779-.179-.899-.539-.12-.421.18-.78.54-.9 4.56-1.021 8.52-.6 11.64 1.32.42.18.479.659.301 1.02zm1.44-3.3c-.301.42-.841.6-1.262.3-3.239-1.98-8.159-2.58-11.939-1.38-.479.12-1.02-.12-1.14-.6-.12-.48.12-1.021.6-1.141C9.6 9.9 15 10.561 18.72 12.84c.361.181.54.78.241 1.2zm.12-3.36C15.24 8.4 8.82 8.16 5.16 9.301c-.6.179-1.2-.181-1.38-.721-.18-.601.18-1.2.72-1.381 4.26-1.26 11.28-1.02 15.721 1.621.539.3.719 1.02.419 1.56-.299.421-1.02.599-1.559.3z")),
    SubscriptionService("deezer", "Deezer", "Música", listOf("DEEZER"), "#A238FF", "#0A0A11", listOf("M.693 10.024c.381 0 .693-1.256.693-2.807 0-1.55-.312-2.807-.693-2.807C.312 4.41 0 5.666 0 7.217s.312 2.808.693 2.808ZM21.038 1.56c-.364 0-.684.805-.91 2.096C19.765 1.446 19.184 0 18.526 0c-.78 0-1.464 2.036-1.784 5-.312-2.158-.788-3.536-1.325-3.536-.745 0-1.386 2.704-1.62 6.472-.442-1.932-1.083-3.145-1.793-3.145s-1.35 1.213-1.793 3.145c-.242-3.76-.874-6.463-1.628-6.463-.537 0-1.013 1.378-1.325 3.535C6.938 2.036 6.262 0 5.474 0c-.658 0-1.247 1.447-1.602 3.665-.217-1.291-.546-2.105-.91-2.105-.675 0-1.221 2.807-1.221 6.272 0 3.466.546 6.273 1.221 6.273.277 0 .537-.476.736-1.273.32 2.928.996 4.938 1.776 4.938.606 0 1.143-1.204 1.507-3.11.251 3.622.875 6.195 1.602 6.195.46 0 .875-1.023 1.187-2.677C10.142 21.6 11 24 12.004 24c1.005 0 1.863-2.4 2.235-5.822.312 1.654.727 2.677 1.186 2.677.728 0 1.352-2.573 1.603-6.195.364 1.906.9 3.11 1.507 3.11.78 0 1.455-2.01 1.775-4.938.208.797.46 1.273.737 1.273.675 0 1.22-2.807 1.22-6.273-.008-3.457-.553-6.272-1.23-6.272ZM23.307 10.024c.381 0 .693-1.256.693-2.807 0-1.55-.312-2.807-.693-2.807-.381 0-.693 1.256-.693 2.807s.312 2.808.693 2.808Z")),
    SubscriptionService("tidal", "TIDAL", "Música", listOf("TIDAL"), "#000000", "#E2E7EA", listOf("M12.012 3.992L8.008 7.996 4.004 3.992 0 7.996 4.004 12l4.004-4.004L12.012 12l-4.004 4.004 4.004 4.004 4.004-4.004L12.012 12l4.004-4.004-4.004-4.004zM16.042 7.996l3.979-3.979L24 7.996l-3.979 3.979z")),
    SubscriptionService("applemusic", "Apple Music", "Música", listOf("APPLE MUSIC"), "#FA243C", "#0A0A11", listOf("M23.994 6.124a9.23 9.23 0 00-.24-2.19c-.317-1.31-1.062-2.31-2.18-3.043a5.022 5.022 0 00-1.877-.726 10.496 10.496 0 00-1.564-.15c-.04-.003-.083-.01-.124-.013H5.986c-.152.01-.303.017-.455.026-.747.043-1.49.123-2.193.4-1.336.53-2.3 1.452-2.865 2.78-.192.448-.292.925-.363 1.408-.056.392-.088.785-.1 1.18 0 .032-.007.062-.01.093v12.223c.01.14.017.283.027.424.05.815.154 1.624.497 2.373.65 1.42 1.738 2.353 3.234 2.801.42.127.856.187 1.293.228.555.053 1.11.06 1.667.06h11.03a12.5 12.5 0 001.57-.1c.822-.106 1.596-.35 2.295-.81a5.046 5.046 0 001.88-2.207c.186-.42.293-.87.37-1.324.113-.675.138-1.358.137-2.04-.002-3.8 0-7.595-.003-11.393zm-6.423 3.99v5.712c0 .417-.058.827-.244 1.206-.29.59-.76.962-1.388 1.14-.35.1-.706.157-1.07.173-.95.045-1.773-.6-1.943-1.536a1.88 1.88 0 011.038-2.022c.323-.16.67-.25 1.018-.324.378-.082.758-.153 1.134-.24.274-.063.457-.23.51-.516a.904.904 0 00.02-.193c0-1.815 0-3.63-.002-5.443a.725.725 0 00-.026-.185c-.04-.15-.15-.243-.304-.234-.16.01-.318.035-.475.066-.76.15-1.52.303-2.28.456l-2.325.47-1.374.278c-.016.003-.032.01-.048.013-.277.077-.377.203-.39.49-.002.042 0 .086 0 .13-.002 2.602 0 5.204-.003 7.805 0 .42-.047.836-.215 1.227-.278.64-.77 1.04-1.434 1.233-.35.1-.71.16-1.075.172-.96.036-1.755-.6-1.92-1.544-.14-.812.23-1.685 1.154-2.075.357-.15.73-.232 1.108-.31.287-.06.575-.116.86-.177.383-.083.583-.323.6-.714v-.15c0-2.96 0-5.922.002-8.882 0-.123.013-.25.042-.37.07-.285.273-.448.546-.518.255-.066.515-.112.774-.165.733-.15 1.466-.296 2.2-.444l2.27-.46c.67-.134 1.34-.27 2.01-.403.22-.043.442-.088.663-.106.31-.025.523.17.554.482.008.073.012.148.012.223.002 1.91.002 3.822 0 5.732z")),
    SubscriptionService("amazonmusic", "Amazon Music", "Música", listOf("AMAZON MUSIC"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_amazonmusic),
    SubscriptionService("icloud", "iCloud+", "Nuvem", listOf("ICLOUD PLUS", "ICLOUD+"), "#3693F3", "#0A0A11", listOf("M13.762 4.29a6.51 6.51 0 0 0-5.669 3.332 3.571 3.571 0 0 0-1.558-.36 3.571 3.571 0 0 0-3.516 3A4.918 4.918 0 0 0 0 14.796a4.918 4.918 0 0 0 4.92 4.914 4.93 4.93 0 0 0 .617-.045h14.42c2.305-.272 4.041-2.258 4.043-4.589v-.009a4.594 4.594 0 0 0-3.727-4.508 6.51 6.51 0 0 0-6.511-6.27z")),
    SubscriptionService("googleone", "Google One", "Nuvem", listOf("GOOGLE ONE"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_googleone),
    SubscriptionService("dropbox", "Dropbox", "Nuvem", listOf("DROPBOX"), "#0061FF", "#E2E7EA", listOf("M6 1.807L0 5.629l6 3.822 6.001-3.822L6 1.807zM18 1.807l-6 3.822 6 3.822 6-3.822-6-3.822zM0 13.274l6 3.822 6.001-3.822L6 9.452l-6 3.822zM18 9.452l-6 3.822 6 3.822 6-3.822-6-3.822zM6 18.371l6.001 3.822 6-3.822-6-3.822L6 18.371z")),
    SubscriptionService("microsoft365", "Microsoft 365", "Produtividade", listOf("MICROSOFT 365", "OFFICE 365"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_microsoft365),
    SubscriptionService("adobe", "Adobe Creative Cloud", "Produtividade", listOf("ADOBE CREATIVE CLOUD", "ADOBE CREATIVE"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_adobe),
    SubscriptionService("canva", "Canva", "Produtividade", listOf("CANVA PRO", "CANVA TEAMS"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_canva),
    SubscriptionService("notion", "Notion", "Produtividade", listOf("NOTION"), "#000000", "#E2E7EA", listOf("M4.459 4.208c.746.606 1.026.56 2.428.466l13.215-.793c.28 0 .047-.28-.046-.326L17.86 1.968c-.42-.326-.981-.7-2.055-.607L3.01 2.295c-.466.046-.56.28-.374.466zm.793 3.08v13.904c0 .747.373 1.027 1.214.98l14.523-.84c.841-.046.935-.56.935-1.167V6.354c0-.606-.233-.933-.748-.887l-15.177.887c-.56.047-.747.327-.747.933zm14.337.745c.093.42 0 .84-.42.888l-.7.14v10.264c-.608.327-1.168.514-1.635.514-.748 0-.935-.234-1.495-.933l-4.577-7.186v6.952L12.21 19s0 .84-1.168.84l-3.222.186c-.093-.186 0-.653.327-.746l.84-.233V9.854L7.822 9.76c-.094-.42.14-1.026.793-1.073l3.456-.233 4.764 7.279v-6.44l-1.215-.139c-.093-.514.28-.887.747-.933zM1.936 1.035l13.31-.98c1.634-.14 2.055-.047 3.082.7l4.249 2.986c.7.513.934.653.934 1.213v16.378c0 1.026-.373 1.634-1.68 1.726l-15.458.934c-.98.047-1.448-.093-1.962-.747l-3.129-4.06c-.56-.747-.793-1.306-.793-1.96V2.667c0-.839.374-1.54 1.447-1.632z")),
    SubscriptionService("githubcopilot", "GitHub Copilot", "Produtividade", listOf("GITHUB COPILOT"), "#000000", "#E2E7EA", listOf("M23.922 16.997C23.061 18.492 18.063 22.02 12 22.02 5.937 22.02.939 18.492.078 16.997A.641.641 0 0 1 0 16.741v-2.869a.883.883 0 0 1 .053-.22c.372-.935 1.347-2.292 2.605-2.656.167-.429.414-1.055.644-1.517a10.098 10.098 0 0 1-.052-1.086c0-1.331.282-2.499 1.132-3.368.397-.406.89-.717 1.474-.952C7.255 2.937 9.248 1.98 11.978 1.98c2.731 0 4.767.957 6.166 2.093.584.235 1.077.546 1.474.952.85.869 1.132 2.037 1.132 3.368 0 .368-.014.733-.052 1.086.23.462.477 1.088.644 1.517 1.258.364 2.233 1.721 2.605 2.656a.841.841 0 0 1 .053.22v2.869a.641.641 0 0 1-.078.256Zm-11.75-5.992h-.344a4.359 4.359 0 0 1-.355.508c-.77.947-1.918 1.492-3.508 1.492-1.725 0-2.989-.359-3.782-1.259a2.137 2.137 0 0 1-.085-.104L4 11.746v6.585c1.435.779 4.514 2.179 8 2.179 3.486 0 6.565-1.4 8-2.179v-6.585l-.098-.104s-.033.045-.085.104c-.793.9-2.057 1.259-3.782 1.259-1.59 0-2.738-.545-3.508-1.492a4.359 4.359 0 0 1-.355-.508Zm2.328 3.25c.549 0 1 .451 1 1v2c0 .549-.451 1-1 1-.549 0-1-.451-1-1v-2c0-.549.451-1 1-1Zm-5 0c.549 0 1 .451 1 1v2c0 .549-.451 1-1 1-.549 0-1-.451-1-1v-2c0-.549.451-1 1-1Zm3.313-6.185c.136 1.057.403 1.913.878 2.497.442.544 1.134.938 2.344.938 1.573 0 2.292-.337 2.657-.751.384-.435.558-1.15.558-2.361 0-1.14-.243-1.847-.705-2.319-.477-.488-1.319-.862-2.824-1.025-1.487-.161-2.192.138-2.533.529-.269.307-.437.808-.438 1.578v.021c0 .265.021.562.063.893Zm-1.626 0c.042-.331.063-.628.063-.894v-.02c-.001-.77-.169-1.271-.438-1.578-.341-.391-1.046-.69-2.533-.529-1.505.163-2.347.537-2.824 1.025-.462.472-.705 1.179-.705 2.319 0 1.211.175 1.926.558 2.361.365.414 1.084.751 2.657.751 1.21 0 1.902-.394 2.344-.938.475-.584.742-1.44.878-2.497Z")),
    SubscriptionService("chatgpt", "ChatGPT", "Produtividade", listOf("CHATGPT", "OPENAI CHATGPT"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_chatgpt),
    SubscriptionService("playstationplus", "PlayStation Plus", "Jogos", listOf("PLAYSTATION PLUS", "PLAYSTATION+", "PS PLUS"), "#0070D1", "#0A0A11", listOf("M8.984 2.596v17.547l3.915 1.261V6.688c0-.69.304-1.151.794-.991.636.18.76.814.76 1.505v5.875c2.441 1.193 4.362-.002 4.362-3.152 0-3.237-1.126-4.675-4.438-5.827-1.307-.448-3.728-1.186-5.39-1.502zm4.656 16.241l6.296-2.275c.715-.258.826-.625.246-.818-.586-.192-1.637-.139-2.357.123l-4.205 1.5V14.98l.24-.085s1.201-.42 2.913-.615c1.696-.18 3.785.03 5.437.661 1.848.601 2.04 1.472 1.576 2.072-.465.6-1.622 1.036-1.622 1.036l-8.544 3.107V18.86zM1.807 18.6c-1.9-.545-2.214-1.668-1.352-2.32.801-.586 2.16-1.052 2.16-1.052l5.615-2.013v2.313L4.205 17c-.705.271-.825.632-.239.826.586.195 1.637.15 2.343-.12L8.247 17v2.074c-.12.03-.256.044-.39.073-1.939.331-3.996.196-6.038-.479z")),
    SubscriptionService("xboxgamepass", "Xbox Game Pass", "Jogos", listOf("XBOX GAME PASS", "XBOX GAMEPASS"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_xboxgamepass),
    SubscriptionService("nintendoswitchonline", "Nintendo Switch Online", "Jogos", listOf("NINTENDO SWITCH ONLINE"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_nintendoswitchonline),
    SubscriptionService("eaplay", "EA Play", "Jogos", listOf("EA PLAY"), "#000000", "#E2E7EA", listOf("M16.635 6.162l-5.928 9.377H4.24l1.508-2.3h4.024l1.474-2.335H2.264L.79 13.239h2.156L0 17.84h12.072l4.563-7.259 1.652 2.66h-1.401l-1.473 2.299h4.347l1.473 2.3H24zm-11.461.107L3.7 8.604l9.52-.035 1.474-2.3z")),
    SubscriptionService("ubisoftplus", "Ubisoft+", "Jogos", listOf("UBISOFT PLUS", "UBISOFT+"), "#000000", "#E2E7EA", listOf("M23.561 11.988C23.301-.304 6.954-4.89.656 6.634c.282.206.661.477.943.672a11.747 11.747 0 00-.976 3.067 11.885 11.885 0 00-.184 2.071C.439 18.818 5.621 24 12.005 24c6.385 0 11.556-5.17 11.556-11.556v-.455zm-20.27 2.06c-.152 1.246-.054 1.636-.054 1.788l-.282.098c-.108-.206-.37-.932-.488-1.908C2.163 10.308 4.7 6.96 8.57 6.33c3.544-.52 6.937 1.68 7.728 4.758l-.282.098c-.087-.087-.228-.336-.77-.878-4.281-4.281-11.002-2.32-11.956 3.74zm11.002 2.081a3.145 3.145 0 01-2.59 1.355 3.15 3.15 0 01-3.155-3.155 3.159 3.159 0 012.927-3.144c1.018-.043 1.972.51 2.416 1.398a2.58 2.58 0 01-.455 2.95c.293.205.575.4.856.595zm6.58.12c-1.669 3.782-5.106 5.766-8.77 5.712-7.034-.347-9.083-8.466-4.38-11.393l.207.206c-.076.108-.358.325-.791 1.182-.51 1.041-.672 2.081-.607 2.732.369 5.67 8.314 6.83 11.045 1.214C21.057 8.217 11.822.401 3.626 6.374l-.184-.184C5.599 2.808 9.816 1.3 13.837 2.309c6.147 1.55 9.453 7.956 7.035 13.94z")),
    SubscriptionService("duolingo", "Duolingo", "Educação", listOf("DUOLINGO"), "#58CC02", "#0A0A11", listOf("M14.484 18.213c1.142 1.033 2.657 1.662 4.316 1.662l.294-.001c1.985-.038 3.749-.976 4.905-2.422v1.98c0 2.522-2.043 4.568-4.567 4.568H4.569C2.045 23.998.002 21.954.002 19.43v-1.92c1.181 1.443 2.976 2.365 4.985 2.365l.35-.001c1.61-.027 3.076-.646 4.191-1.648.555.764 1.456 1.26 2.473 1.26 1.023 0 1.928-.502 2.483-1.273zm-5.349-.996c-.989 1.022-2.375 1.658-3.909 1.658h-.239c-2.229 0-4.146-1.343-4.987-3.262v-7.16c.281-.64.68-1.216 1.169-1.699-.035-.731.132-1.469.511-2.128.256-.44.867-.504 1.21-.124l.766.851c.007-.003.014-.003.021-.005-.098-.78.037-1.587.419-2.308.24-.45.757-.53 1.114-.164 0 0 3.939 3.979 4.035 4.084 1.542 1.348 4.066 1.287 5.686-.18.002-.003.007-.005.009-.007.042-.042 3.855-3.9 3.855-3.9.3361-.3451.8619-.3101 1.113.164.385.724.518 1.535.417 2.32.002.001.003.001.004.002l.007.002c.001 0 .002 0 .003.001l.776-.86c.342-.38.954-.316 1.207.124.387.673.553 1.427.509 2.173.496.501.897 1.099 1.169 1.762v6.941c-.816 1.978-2.761 3.373-5.032 3.373H18.8c-1.547 0-2.945-.648-3.936-1.686a.8386.8386 0 0 0-.009-.067c.313-.017.528-.162.688-.33.152-.16.299-.397.299-.776 0 0-.022-.312-.024-.324.693.767 1.696 1.249 2.811 1.249 2.092 0 3.787-1.696 3.787-3.787v-2.243c0-2.092-1.697-3.787-3.787-3.787-2.093 0-3.787 1.695-3.787 3.787v2.243c0 .266.027.526.079.776-.712-.784-1.744-1.278-2.842-1.278-1.239 0-2.339.523-3.064 1.355.063-.274.097-.56.097-.853v-2.243c0-2.092-1.697-3.787-3.788-3.787-2.09 0-3.787 1.695-3.787 3.787v2.243c0 2.093 1.697 3.787 3.787 3.787 1.151 0 2.182-.513 2.876-1.322-.008.035-.039.395-.039.395 0 .378.147.616.298.775.16.168.374.312.688.331a.7783.7783 0 0 0-.012.097zm.997.073c.729.131 1.733.305 1.792.305h.157c.059 0 1.789-.303 1.789-.303-.327.705-1.041 1.194-1.869 1.194-.829 0-1.543-.49-1.869-1.196zm-.971-1.379c.246-1.313 1.462-2.259 2.918-2.259 1.324 0 2.521.97 2.763 2.259v.105c0 .082-.029.115-.103.106l-2.658.473h-.157l-2.66-.476c-.075.01-.103-.023-.103-.105Zm8.023-6.392c.255-.14.549-.22.861-.22.992 0 1.798.804 1.798 1.798v1.919c0 .991-.804 1.797-1.798 1.797-.991 0-1.797-.803-1.797-1.797v-1.542c.034.003.068.005.103.005.64 0 1.16-.518 1.16-1.156 0-.312-.125-.596-.327-.804zM5.162 9.461c.227-.104.48-.162.746-.162.991 0 1.798.804 1.798 1.798v1.919c0 .991-.804 1.797-1.798 1.797-.991 0-1.797-.803-1.797-1.797v-1.571c.089.022.182.034.278.034.641 0 1.16-.518 1.16-1.156 0-.342-.149-.65-.387-.862ZM.002 6.554V4.568C.002 2.044 2.045 0 4.569 0h14.865c2.522 0 4.565 2.044 4.565 4.568v2.041a5.1847 5.1847 0 0 0-.164-.197 4.8592 4.8592 0 0 0-.646-2.284c-.433-.754-1.315-1.037-2.07-.786a4.785 4.785 0 0 0-.327-.774h-.001c-.287-.54-.758-.835-1.248-.908-.493-.073-1.033.072-1.464.515l-3.82 3.864c-1.226 1.11-3.127 1.199-4.313.205-.103-.109-4.025-4.071-4.025-4.071-.427-.438-.966-.584-1.46-.51-.489.073-.961.367-1.248.907v.002c-.133.25-.241.508-.327.771-.753-.252-1.635.029-2.071.782 0 0-.001.001-.001.002-.4.694-.613 1.459-.645 2.23-.057.065-.113.13-.167.197z")),
    SubscriptionService("alura", "Alura", "Educação", listOf("ALURA"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_alura),
    SubscriptionService("coursera", "Coursera", "Educação", listOf("COURSERA"), "#0056D2", "#E2E7EA", listOf("M11.374 23.977c-4.183-.21-8.006-2.626-9.959-6.347-2.097-3.858-1.871-8.864.732-12.454C4.748 1.338 9.497-.698 14.281.23c4.583.857 8.351 4.494 9.358 8.911 1.122 4.344-.423 9.173-3.925 12.04-2.289 1.953-5.295 2.956-8.34 2.797zm7.705-8.05a588.737 588.737 0 0 0-3.171-1.887c-.903 1.483-2.885 2.248-4.57 1.665-2.024-.639-3.394-2.987-2.488-5.134.801-2.009 2.79-2.707 4.357-2.464a4.19 4.19 0 0 1 2.623 1.669c1.077-.631 2.128-1.218 3.173-1.855-2.03-3.118-6.151-4.294-9.656-2.754-3.13 1.423-4.89 4.68-4.388 7.919.54 3.598 3.73 6.486 7.716 6.404a7.664 7.664 0 0 0 6.404-3.563z")),
    SubscriptionService("strava", "Strava", "Saúde", listOf("STRAVA"), "#FC4C02", "#0A0A11", listOf("M15.387 17.944l-2.089-4.116h-3.065L15.387 24l5.15-10.172h-3.066m-7.008-5.599l2.836 5.598h4.172L10.463 0l-7 13.828h4.169")),
    SubscriptionService("headspace", "Headspace", "Saúde", listOf("HEADSPACE"), "#F47D31", "#0A0A11", listOf("M23.9711 11.8612c.279 3.8878-1.5272 6.0933-2.6155 7.6357-1.694 1.7856-3.8397 4.2203-9.291 4.3565-4.6237.1827-6.8957-1.8508-8.8034-3.617-2.487-2.7336-3.1366-4.3512-3.261-8.3752-.0118-2.467.9397-4.9292 2.6025-7.0954C4.934 1.4736 8.6408.3699 12.0646.1426c3.5923-.1392 6.4493 1.6723 8.3993 3.624 2.4963 2.632 3.2629 4.8923 3.5054 8.0946Z")),
    SubscriptionService("calm", "Calm", "Saúde", listOf("CALM PREMIUM", "CALM SUBSCRIPTION"), "#0A0A11", "#E2E7EA", listOf(), R.drawable.brand_calm),
)
private fun norm(value:String):String = Normalizer.normalize(value,Normalizer.Form.NFKD).replace(Regex("[\\u0300-\\u036f]"),"").uppercase(Locale.ROOT).replace("+"," PLUS ").replace(Regex("[^A-Z0-9]+")," ").trim().replace(Regex("\\s+")," ")
fun subscriptionFor(title:String, category:String, kind:String, knownSubscription:Boolean=false): SubscriptionService? {
    val t=norm(title)
    if (kind != "expense" || Regex("(^| )(ESTORNO|REEMBOLSO|DEVOLUCAO)( |$)").containsMatchIn(t)) return null
    if (category != "subscriptions" && !knownSubscription) return null
    val matches=subscriptionCatalog.filter { service -> service.aliases.any { (" $t ").contains(" ${norm(it)} ") } }
    return matches.singleOrNull()
}
fun searchSubscriptions(query:String):List<SubscriptionService> {
    val words=norm(query).split(' ').filter { it.isNotEmpty() }
    return subscriptionCatalog.filter { service -> val haystack=norm(listOf(service.name,service.category).plus(service.aliases).joinToString(" ")); words.all { it in haystack } }
}
private fun assetColor(value:String):Color = Color(android.graphics.Color.parseColor(value))
private fun brandVector(paths: List<String>): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        paths.forEach { data ->
            addPath(pathData = PathParser().parsePathString(data).toNodes(), fill = SolidColor(Color.Black))
        }
    }.build()

private val kattoIconCache = java.util.concurrent.ConcurrentHashMap<String, ImageVector>()

// Optical adjustments in the 24 × 24 viewport, independent of control layout.
private val solarOpticalOffsets = mapOf(
    "edit" to Offset(0f, -0.5f),
    "delete" to Offset(0f, 0.25f),
    "moon" to Offset(0.5f, -0.5f),
    "download" to Offset(0f, -0.75f),
    "chart" to Offset(-0.5f, -0.5f),
    "upload" to Offset(0f, -0.75f),
    "bank" to Offset(0f, -0.5f),
    "home" to Offset(0f, -0.5f),
    "cart" to Offset(0.75f, -0.25f),
    "plane" to Offset(0f, -0.75f),
)

// Katto category outlines share the same viewport and line weight as the navigation icons.
private val categoryOutlinePaths = mapOf(
    "personal" to listOf(
        SolarPath("M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z"),
        SolarPath("M4.5 20v-1a4.5 4.5 0 0 1 4.5-4.5h6a4.5 4.5 0 0 1 4.5 4.5v1a1 1 0 0 1-1 1h-13a1 1 0 0 1-1-1Z"),
    ),
    "school" to listOf(
        SolarPath("M12 6c-2.7-2-5.6-2.1-8.5-1.2a1 1 0 0 0-.7 1V18a1 1 0 0 0 1.3 1c2.6-.7 5.2-.5 7.9 1.5 2.7-2 5.3-2.2 7.9-1.5a1 1 0 0 0 1.3-1V5.8a1 1 0 0 0-.7-1C17.6 3.9 14.7 4 12 6Z"),
        SolarPath("M12 6v14.5M6 9h2.5M6 12.5h2.5M15.5 9H18m-2.5 3.5H18"),
    ),
    "coffee" to listOf(
        SolarPath("M4 9h13v4a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5V9Zm13 1h1.5a2.5 2.5 0 0 1 0 5H17M3 21h17M8 6c-1.4-1.3 1.4-2 0-3m4 3c-1.4-1.3 1.4-2 0-3"),
    ),
    "pets" to listOf(
        SolarPath("M8.5 12.5c-1.6 2-4.1 2.9-4.1 5.3 0 1.8 1.3 2.7 2.8 2.7 1.6 0 3.1-1 4.8-1s3.2 1 4.8 1c1.5 0 2.8-.9 2.8-2.7 0-2.4-2.5-3.3-4.1-5.3a4.5 4.5 0 0 0-7 0Z"),
        SolarPath("M10 6a1.7 2.5 0 1 1-3.4 0A1.7 2.5 0 1 1 10 6Zm7.4 0a1.7 2.5 0 1 1-3.4 0 1.7 2.5 0 1 1 3.4 0ZM6 10a1.6 2 0 1 1-3.2 0A1.6 2 0 1 1 6 10Zm15.2 0a1.6 2 0 1 1-3.2 0 1.6 2 0 1 1 3.2 0Z"),
    ),
    "gamepad" to listOf(
        SolarPath("M8 6h8c2.6 0 4.4 1.7 4.8 4.5l1 5.6c.5 2.8-2.6 4.4-4.4 2.2L15 15.5H9l-2.4 2.8c-1.8 2.2-4.9.6-4.4-2.2l1-5.6C3.6 7.7 5.4 6 8 6Z"),
        SolarPath("M6 11h4m-2-2v4m7.5-2h.1m2.4 2h.1"),
    ),
    "other" to listOf(
        SolarPath("M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z"),
        SolarPath("M8 12h.1m3.9 0h.1m3.9 0h.1"),
    ),
)

internal fun kattoIconVector(name: String): ImageVector {
    val icon = if (name in solarLinearPaths || name in categoryOutlinePaths) name else "grid"
    return kattoIconCache.computeIfAbsent(icon) {
        ImageVector.Builder(name = icon, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            val offset = solarOpticalOffsets[icon]
            val contactless = icon == "contactless"
            when {
                offset != null -> addGroup(translationX = offset.x, translationY = offset.y)
                contactless -> addGroup(rotate = 90f, pivotX = 12f, pivotY = 12f)
            }
            (categoryOutlinePaths[icon] ?: solarLinearPaths.getValue(icon)).forEach { path ->
                addPath(
                    pathData = PathParser().parsePathString(path.data).toNodes(),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.5f,
                    strokeLineCap = path.cap,
                    strokeLineJoin = path.join,
                )
            }
            if (offset != null || contactless) clearGroup()
        }.build()
    }
}

@Composable
internal fun KattoIcon(name: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val icon = remember(name) { kattoIconVector(name) }
    Icon(imageVector = icon, contentDescription = null, modifier = modifier, tint = tint)
}
@Composable fun SubscriptionBadge(service:SubscriptionService?, modifier:Modifier=Modifier) {
    val artwork = service?.artwork
    val plate = when {
        artwork != null -> assetColor("#E2E7EA")
        service != null && service.hasIcon -> assetColor(service.plate)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Box(modifier.size(Space.xxl).background(plate,RoundedCornerShape(Space.md)),contentAlignment=Alignment.Center) {
        when {
            artwork != null -> Image(painterResource(artwork), contentDescription = null, modifier = Modifier.size(Space.xl))
            service != null && service.hasIcon -> {
                val image = remember(service.id) { brandVector(service.paths) }
                Icon(image, contentDescription = null, modifier = Modifier.size(Space.lg), tint = assetColor(service.color))
            }
            else -> KattoIcon("repeat",Modifier.size(Space.lg))
        }
    }
}
@Composable fun KattoExpandableNavigation(tabs:List<String>, selected:String, onSelect:(String)->Unit) {
    val names=mapOf("Resumo" to "dashboard","Extrato" to "receipt","Agenda" to "calendar","Planejar" to "pig")
    Surface(color=MaterialTheme.colorScheme.surface, modifier=Modifier.fillMaxWidth(),tonalElevation=0.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(Space.sm).background(MaterialTheme.colorScheme.surfaceVariant,RoundedCornerShape(50)).padding(Space.xs),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            tabs.forEach { tab ->
                val active=selected==tab
                Row(Modifier.heightIn(min=48.dp).widthIn(min=48.dp).background(if(active) MaterialTheme.colorScheme.primary else Color.Transparent,RoundedCornerShape(50)).selectable(selected=active,role=Role.Tab){onSelect(tab)}.semantics { contentDescription=tab }.padding(horizontal=Space.sm),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                    KattoIcon(names[tab] ?: "grid",Modifier.size(20.dp),if(active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    if(active){Spacer(Modifier.width(Space.xs));Text(tab,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onPrimary,maxLines=1)}
                }
            }
        }
    }
}
@Composable fun KattoThemeToggle() {
    val context=androidx.compose.ui.platform.LocalContext.current
    val dark=androidx.compose.foundation.isSystemInDarkTheme()
    val mode=currentThemeMode()
    val resolved=ThemeSettings.isDark(mode,dark)
    IconButton(onClick={ThemeSettings.save(context,if(resolved)ThemeMode.LIGHT else ThemeMode.DARK)},modifier=Modifier.size(Space.xxl)) {
        Box(Modifier.semantics { contentDescription=if(resolved) "Ativar tema claro" else "Ativar tema escuro" }) { KattoIcon(if(resolved) "sun" else "moon") }
    }
}

/** Analytical colors remain stable for a category ID and do not mutate the stored category. */
fun categoryChartColor(id:String,dark:Boolean):Color {
    val index=when(id){"home"->0;"leisure"->1;"food"->2;"health"->3;"transport"->4;"subscriptions"->5;"income"->6;"other"->7;else->Math.floorMod(id.hashCode(),8)}
    val light=listOf(0xFF0072B2,0xFF6F56B5,0xFFBC5200,0xFF008563,0xFFAA4F8D,0xFF946500,0xFF606873,0xFF477DA8)
    val darkColors=listOf(0xFF56B4E9,0xFFA494FF,0xFFFF9561,0xFF58C4A2,0xFFDE95C1,0xFFEAC54F,0xFFA0ACB9,0xFF75A8CF)
    return Color((if(dark) darkColors else light)[index])
}


/** Optional suggestions select a name only; they never establish an active subscription. */
@Composable fun SubscriptionSuggestionPicker(onPick:(SubscriptionService)->Unit) {
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        TextButton(onClick={expanded=!expanded}) { Text(if(expanded) "Ocultar sugestões de serviços" else "Escolher serviço do catálogo") }
        if(expanded) {
            OutlinedTextField(query,{query=it},label={Text("Buscar serviço")},singleLine=true,modifier=Modifier.fillMaxWidth())
            val matches=searchSubscriptions(query)
            if(matches.isEmpty()) Text("Nenhum serviço encontrado.",style=MaterialTheme.typography.bodyMedium)
            matches.take(6).forEach { service ->
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable { onPick(service);expanded=false }.padding(Space.sm),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
                    SubscriptionBadge(service);Column { Text(service.name);Text(service.category,style=MaterialTheme.typography.bodySmall) }
                }
            }
            if(matches.size>6) Text("Digite para encontrar mais serviços.",style=MaterialTheme.typography.bodySmall)
        }
    }
}
