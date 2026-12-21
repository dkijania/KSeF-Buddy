/*
 * Copyright 2026 dkijania (KSeF Buddy)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kgurgul.openksef.buddy.variant

import org.koin.dsl.module

/**
 * Release nie zawiera trybu demo ani fikcyjnych faktur. Źródło faktur z KSeF dojdzie w etapie 4; do
 * tego czasu ścieżka Buddy w release jest niedostępna.
 */
val buddyVariantModule = module {}
