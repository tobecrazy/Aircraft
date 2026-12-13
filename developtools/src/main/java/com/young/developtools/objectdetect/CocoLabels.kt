package com.young.developtools.objectdetect

import androidx.annotation.StringRes
import com.young.developtools.R

/** Number of COCO classes the bundled YOLOv8n model predicts. */
internal const val COCO_CLASS_COUNT = 80

/**
 * Localized display name for a COCO class id.
 *
 * The order is fixed by assets/object_detection/labels_coco.txt, which stays in
 * English because it doubles as the model class order; the UI resolves this table
 * instead so the overlay follows the app locale. Unknown ids return null and the
 * caller falls back to the label the detector reported.
 */
@StringRes
internal fun cocoLabelRes(classId: Int): Int? = COCO_LABEL_RES.getOrNull(classId)

private val COCO_LABEL_RES = intArrayOf(
    R.string.camera_scan_coco_person,
    R.string.camera_scan_coco_bicycle,
    R.string.camera_scan_coco_car,
    R.string.camera_scan_coco_motorcycle,
    R.string.camera_scan_coco_airplane,
    R.string.camera_scan_coco_bus,
    R.string.camera_scan_coco_train,
    R.string.camera_scan_coco_truck,
    R.string.camera_scan_coco_boat,
    R.string.camera_scan_coco_traffic_light,
    R.string.camera_scan_coco_fire_hydrant,
    R.string.camera_scan_coco_stop_sign,
    R.string.camera_scan_coco_parking_meter,
    R.string.camera_scan_coco_bench,
    R.string.camera_scan_coco_bird,
    R.string.camera_scan_coco_cat,
    R.string.camera_scan_coco_dog,
    R.string.camera_scan_coco_horse,
    R.string.camera_scan_coco_sheep,
    R.string.camera_scan_coco_cow,
    R.string.camera_scan_coco_elephant,
    R.string.camera_scan_coco_bear,
    R.string.camera_scan_coco_zebra,
    R.string.camera_scan_coco_giraffe,
    R.string.camera_scan_coco_backpack,
    R.string.camera_scan_coco_umbrella,
    R.string.camera_scan_coco_handbag,
    R.string.camera_scan_coco_tie,
    R.string.camera_scan_coco_suitcase,
    R.string.camera_scan_coco_frisbee,
    R.string.camera_scan_coco_skis,
    R.string.camera_scan_coco_snowboard,
    R.string.camera_scan_coco_sports_ball,
    R.string.camera_scan_coco_kite,
    R.string.camera_scan_coco_baseball_bat,
    R.string.camera_scan_coco_baseball_glove,
    R.string.camera_scan_coco_skateboard,
    R.string.camera_scan_coco_surfboard,
    R.string.camera_scan_coco_tennis_racket,
    R.string.camera_scan_coco_bottle,
    R.string.camera_scan_coco_wine_glass,
    R.string.camera_scan_coco_cup,
    R.string.camera_scan_coco_fork,
    R.string.camera_scan_coco_knife,
    R.string.camera_scan_coco_spoon,
    R.string.camera_scan_coco_bowl,
    R.string.camera_scan_coco_banana,
    R.string.camera_scan_coco_apple,
    R.string.camera_scan_coco_sandwich,
    R.string.camera_scan_coco_orange,
    R.string.camera_scan_coco_broccoli,
    R.string.camera_scan_coco_carrot,
    R.string.camera_scan_coco_hot_dog,
    R.string.camera_scan_coco_pizza,
    R.string.camera_scan_coco_donut,
    R.string.camera_scan_coco_cake,
    R.string.camera_scan_coco_chair,
    R.string.camera_scan_coco_couch,
    R.string.camera_scan_coco_potted_plant,
    R.string.camera_scan_coco_bed,
    R.string.camera_scan_coco_dining_table,
    R.string.camera_scan_coco_toilet,
    R.string.camera_scan_coco_tv,
    R.string.camera_scan_coco_laptop,
    R.string.camera_scan_coco_mouse,
    R.string.camera_scan_coco_remote,
    R.string.camera_scan_coco_keyboard,
    R.string.camera_scan_coco_cell_phone,
    R.string.camera_scan_coco_microwave,
    R.string.camera_scan_coco_oven,
    R.string.camera_scan_coco_toaster,
    R.string.camera_scan_coco_sink,
    R.string.camera_scan_coco_refrigerator,
    R.string.camera_scan_coco_book,
    R.string.camera_scan_coco_clock,
    R.string.camera_scan_coco_vase,
    R.string.camera_scan_coco_scissors,
    R.string.camera_scan_coco_teddy_bear,
    R.string.camera_scan_coco_hair_drier,
    R.string.camera_scan_coco_toothbrush,
)
