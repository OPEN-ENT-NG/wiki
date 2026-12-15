/*
 * Copyright © Région Nord Pas de Calais-Picardie,  Département 91, Région Aquitaine-Limousin-Poitou-Charentes, 2016.
 *
 * This file is part of OPEN ENT NG. OPEN ENT NG is a versatile ENT Project based on the JVM and ENT Core Project.
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation (version 3 of the License).
 *
 * For the sake of explanation, any module that communicate over native
 * Web protocols, such as HTTP, with OPEN ENT NG is outside the scope of this
 * license and could be license under its own terms. This is merely considered
 * normal use of OPEN ENT NG, and does not fall under the heading of "covered work".
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package net.atos.entng.wiki;

import fr.wseduc.transformer.ContentTransformerFactoryProvider;
import fr.wseduc.transformer.IContentTransformerClient;
import fr.wseduc.webutils.collections.SharedDataHelper;
import io.edifice.events.vertx.AbstractBrokerListener;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.eventbus.MessageConsumer;
import io.vertx.core.json.JsonObject;
import net.atos.entng.wiki.broker.AIWikiGeneratorListenerImpl;
import net.atos.entng.wiki.config.WikiConfig;
import net.atos.entng.wiki.controllers.WikiController;
import net.atos.entng.wiki.exercices.BrokerExercicesNats;
import net.atos.entng.wiki.exercices.DefaultExercicesHostStore;
import net.atos.entng.wiki.exercices.ExercicesArchiveClient;
import net.atos.entng.wiki.exercices.ExercicesArchiveRepositoryEvents;
import net.atos.entng.wiki.exercices.ExercicesHostBrokerListenerImpl;
import net.atos.entng.wiki.exercices.ExercicesHostService;
import net.atos.entng.wiki.exercices.ExercicesPageCopier;
import net.atos.entng.wiki.explorer.WikiExplorerPlugin;
import net.atos.entng.wiki.listeners.ResourceBrokerListenerImpl;
import net.atos.entng.wiki.service.WikiRepositoryEvents;
import net.atos.entng.wiki.service.WikiSearchingEvents;

import java.util.*;

import net.atos.entng.wiki.service.WikiService;
import net.atos.entng.wiki.service.WikiServiceMongoImpl;
import org.entcore.broker.api.ENTBrokerListener;
import org.entcore.broker.api.utils.AddressParameter;
import org.entcore.broker.api.utils.BrokerProxyUtils;
import org.entcore.common.audience.AudienceHelper;
import org.entcore.common.bus.WorkspaceHelper;
import org.entcore.common.editor.ContentTransformerEventRecorderFactory;
import org.entcore.common.editor.IContentTransformerEventRecorder;
import org.entcore.common.explorer.IExplorerPluginClient;
import org.entcore.common.explorer.impl.ExplorerRepositoryEvents;
import org.entcore.common.http.BaseServer;
import org.entcore.common.http.filter.ShareAndOwner;
import org.entcore.common.mongodb.MongoDbConf;
import org.entcore.common.resources.ResourceBrokerRepositoryEvents;
import org.entcore.common.service.impl.MongoDbSearchService;
import org.entcore.common.share.ShareService;
import org.entcore.common.share.impl.ShareBrokerListenerImpl;
import org.entcore.common.storage.StorageFactory;
import org.entcore.common.storage.impl.MongoDBApplicationStorage;
import org.entcore.common.user.RepositoryEvents;

import static java.util.Optional.empty;

public class Wiki extends BaseServer {
    public static final String APPLICATION = "wiki";
    public static final String WIKI_TYPE = "wiki";

    public static final String WIKI_GEN_CONFIG_KEY = "wiki-gen";

	public static final String WIKI_COLLECTION = "wiki";
	public static final String REVISIONS_COLLECTION = "wikiRevisions";
    public static final String DOCUMENTS_COLLECTION = "documents";

    public static final String PDF_CONTENT_TYPE = "application/pdf";

    /** Milliseconds to wait for a chunk of an exercise package (archives). */
    private static final long EXERCICES_ARCHIVE_TIMEOUT = 30000L;
    /** Milliseconds to wait for the import of an exercise package (archives). */
    private static final long EXERCICES_IMPORT_TIMEOUT = 120000L;
    /**
     * Largest exercise package in an archive: the default import limit of Exercices
     * ({@code H5P_IMPORT_MAX_MB}, 200 MiB), which also bounds its exports. A lower limit would
     * give up an exercise the service accepted when its wiki is exported, imported or duplicated.
     */
    static final long EXERCICES_ARCHIVE_MAX_SIZE = 200L * 1024 * 1024;
    /** Most exercises exported or imported with one wiki. */
    private static final int EXERCICES_ARCHIVE_MAX_PER_WIKI = 200;
    /** Milliseconds for all the exercises of one export or import of wikis. */
    private static final long EXERCICES_ARCHIVE_TIME_LIMIT = 10L * 60 * 1000;
    /** Milliseconds to wait for the copy of one exercise of a duplicated page. */
    private static final long EXERCICES_COPY_TIMEOUT = 30000L;
    /** Most copies of exercises for one duplicated page: distinct exercises times target wikis. */
    private static final int EXERCICES_DUPLICATE_MAX = 200;

	private WikiExplorerPlugin plugin;

	private MessageConsumer<Object> audienceRightChecker;

    private AbstractBrokerListener aiWikiListener;

    private ENTBrokerListener exercicesHostListener;

	@Override
    public void start(Promise<Void> startPromise) throws Exception {
        final Promise<Void> promise = Promise.promise();
        super.start(promise);
        promise.future()
            .compose(init -> SharedDataHelper.getInstance().getLocalMulti("server", "content-transformer"))
            .compose(configMap ->
                StorageFactory.build(vertx, config, new MongoDBApplicationStorage(DOCUMENTS_COLLECTION, Wiki.class.getSimpleName()))
                    .compose(storageFactory ->
                        StorageFactory.build(vertx, config.getJsonObject(WIKI_GEN_CONFIG_KEY))
                            .compose(wikiGenStorageFactory ->
                                initWiki(configMap, storageFactory, wikiGenStorageFactory)
                            )
                    )
            )
            .onComplete(startPromise);
    }

	public Future<Void> initWiki(final Map<String, Object> wikiConfigMap, StorageFactory workspaceStorage,  StorageFactory wikiGenStorage){

		WikiConfig wikiConfig = new WikiConfig(config);
        WorkspaceHelper workspaceHelper = new WorkspaceHelper(vertx.eventBus(), workspaceStorage.getStorage());

		// Set Explorer Plugin
        final IExplorerPluginClient mainClient = IExplorerPluginClient.withBus(vertx, APPLICATION, WIKI_TYPE);
		final Map<String, IExplorerPluginClient> pluginClientPerCollection = new HashMap<>();
        pluginClientPerCollection.put(WIKI_COLLECTION, mainClient);
		
        // Set Repository Events
		final RepositoryEvents explorerRepository = new ExplorerRepositoryEvents(new WikiRepositoryEvents(vertx), pluginClientPerCollection, mainClient);
		final RepositoryEvents resourceRepository = new ResourceBrokerRepositoryEvents(explorerRepository, vertx, APPLICATION, WIKI_TYPE);
        // Exercises travel with the wikis in archives (export, import, duplication)
        if (isExercicesBrokerEnabled()) {
            final ExercicesArchiveClient exercicesArchive = new ExercicesArchiveClient(new BrokerExercicesNats(vertx), vertx,
                    config.getLong("exercices-archive-timeout", EXERCICES_ARCHIVE_TIMEOUT),
                    config.getLong("exercices-import-timeout", EXERCICES_IMPORT_TIMEOUT),
                    config.getLong("exercices-archive-max-size", EXERCICES_ARCHIVE_MAX_SIZE));
            // Rights on the exported wikis, as given to the Exercices service: exercise packages
            // (answers included) are exported only for their contributors, or for the teachers
            // and staff who read them
            final ExercicesHostService exercicesHosts = new ExercicesHostService(
                    new DefaultExercicesHostStore(WIKI_COLLECTION, securedActions));
            setRepositoryEvents(new ExercicesArchiveRepositoryEvents(resourceRepository, exercicesArchive, WIKI_COLLECTION, vertx,
                    config.getInteger("exercices-archive-max-per-wiki", EXERCICES_ARCHIVE_MAX_PER_WIKI),
                    config.getLong("exercices-archive-time-limit", EXERCICES_ARCHIVE_TIME_LIMIT), mainClient,
                    exercicesHosts));
        } else {
            setRepositoryEvents(resourceRepository);
        }
		
        // Set Searching Events
        if (config.getBoolean("searching-event", true)) {
			setSearchingEvents(new WikiSearchingEvents(new MongoDbSearchService(WIKI_COLLECTION)));
		}

		// Tiptap Transformer
		ContentTransformerFactoryProvider.init(vertx);
		final JsonObject contentTransformerConfig = this.getContentTransformerConfig((String) wikiConfigMap.get("content-transformer")).orElse(null);
		final IContentTransformerClient contentTransformerClient = ContentTransformerFactoryProvider.getFactory("wiki", contentTransformerConfig).create();
		final IContentTransformerEventRecorder contentTransformerEventRecorder = new ContentTransformerEventRecorderFactory("wiki", contentTransformerConfig).create();

        return WikiExplorerPlugin.create(securedActions).compose(p -> {
            this.plugin = p;

            // Audience Helper
            AudienceHelper audienceHelper = new AudienceHelper(vertx);

            final String platformId = config.getString("platform-name", "unnamed-pf");
            // Exercises of a duplicated page become new exercises hosted by the target wiki
            final ExercicesPageCopier exercicesPageCopier = isExercicesBrokerEnabled()
                ? new ExercicesPageCopier(new BrokerExercicesNats(vertx),
                    config.getLong("exercices-copy-timeout", EXERCICES_COPY_TIMEOUT),
                    config.getInteger("exercices-duplicate-max", EXERCICES_DUPLICATE_MAX))
                : null;
            // Pass the Explorer plugin, the Tiptap transformer and the event recorder to the Wiki Service
            WikiService wikiService = new WikiServiceMongoImpl(vertx, platformId, WIKI_COLLECTION, this.plugin,
                contentTransformerClient, contentTransformerEventRecorder, audienceHelper, workspaceHelper, wikiGenStorage.getStorage(),
                exercicesPageCopier);

            // Add Wiki Controller
            final WikiController wikiController = new WikiController(WIKI_COLLECTION, wikiConfig, this.plugin, wikiService);
            addController(wikiController);

            // Set Mongo Collection
            MongoDbConf.getInstance().setCollection(WIKI_COLLECTION);

            setDefaultResourceFilter(new ShareAndOwner());

            // Start Explorer plugin
            this.plugin.start();

            audienceRightChecker = audienceHelper.listenForRightsCheck("wiki", "page", wikiService);
            // add broker listener for workspace resources
            BrokerProxyUtils.addBrokerProxy(new ResourceBrokerListenerImpl(), vertx, new AddressParameter("application", "wiki"));
            // add broker listener for share service
            final ShareService shareService = this.plugin.createShareService(new HashMap<>());
            BrokerProxyUtils.addBrokerProxy(new ShareBrokerListenerImpl(this.securedActions, shareService), vertx, new AddressParameter("application", "wiki"));
            // add broker listener for wiki ai service
            aiWikiListener = new AIWikiGeneratorListenerImpl(vertx, platformId, wikiService);
            aiWikiListener.start().onFailure(err -> log.error("Could not start the AI wiki broker listener", err));
            // add broker listener for the rights of the Exercices service on the exercises of a wiki
            if (isExercicesBrokerEnabled()) {
                exercicesHostListener = new ExercicesHostBrokerListenerImpl(vertx, new ExercicesHostService(
                        new DefaultExercicesHostStore(WIKI_COLLECTION, this.plugin.getSecuredActions())));
                return exercicesHostListener.start();
            }
            return Future.succeededFuture();
        });
    }

    /**
     * Exercises in wiki pages talk to the Exercices service over NATS: off when the broker is
     * disabled, or with {@code "exercices-enabled": false} on platforms without that service.
     */
    private boolean isExercicesBrokerEnabled() {
        return config.getBoolean("broker-enabled", true) && config.getBoolean("exercices-enabled", true);
    }

    private Optional<JsonObject> getContentTransformerConfig(final String contentTransformerRawConfig) {
		final Optional<JsonObject> contentTransformerConfig;
		if(contentTransformerRawConfig == null) {
			contentTransformerConfig = empty();
		} else {
			contentTransformerConfig = Optional.of(new JsonObject(contentTransformerRawConfig));
		}
		return contentTransformerConfig;
	}

	@Override
	public void stop() throws Exception {
		super.stop();

		if (this.plugin != null) {
			this.plugin.stop();
		}

		if (aiWikiListener != null) {
			aiWikiListener.stop();
		}

		if (exercicesHostListener != null) {
			exercicesHostListener.stop();
		}

		if (audienceRightChecker != null) {
			audienceRightChecker.unregister();
		}
	}
}
